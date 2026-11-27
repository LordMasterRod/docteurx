package cd.docteurx.service;

import cd.docteurx.domain.AlerteUrgence;
import cd.docteurx.domain.Appel;
import cd.docteurx.domain.Role;
import cd.docteurx.domain.Appel.Statut;
import cd.docteurx.domain.Conversation;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.AppelRepository;
import cd.docteurx.temps.DiffuseurTempsReel;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.AppelDtos.AppelDto;
import cd.docteurx.web.dto.AppelDtos.ConfigDto;
import cd.docteurx.web.dto.AppelDtos.EvenementAppelDto;
import cd.docteurx.web.dto.AppelDtos.SignalDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Appels audio / vidéo de téléconsultation.
 * Le serveur gère la sonnerie, l'état de l'appel, le journal et les notifications ;
 * la signalisation WebRTC (offre, réponse, candidats ICE) transite par le flux temps réel.
 */
@Service
public class AppelService {

    public static final int SONNERIE_SECONDES = 45;
    private static final Set<Statut> ACTIFS = Set.of(Statut.SONNERIE, Statut.EN_COURS);
    private static final Set<String> SIGNAUX = Set.of("offer", "answer", "ice");

    private final AppelRepository appels;
    private final ConversationService conversations;
    private final UrgenceService urgences;
    private final NotificationService notifications;
    private final DiffuseurTempsReel diffuseur;
    private final String stun;
    private final String turnUrls;
    private final String turnUtilisateur;
    private final String turnSecret;

    public AppelService(AppelRepository appels, ConversationService conversations, UrgenceService urgences,
                        NotificationService notifications, DiffuseurTempsReel diffuseur,
                        @Value("${docteurx.appels.stun:stun:stun.l.google.com:19302}") String stun,
                        @Value("${docteurx.appels.turn-urls:}") String turnUrls,
                        @Value("${docteurx.appels.turn-utilisateur:}") String turnUtilisateur,
                        @Value("${docteurx.appels.turn-secret:}") String turnSecret) {
        this.appels = appels;
        this.conversations = conversations;
        this.urgences = urgences;
        this.notifications = notifications;
        this.diffuseur = diffuseur;
        this.stun = stun;
        this.turnUrls = turnUrls;
        this.turnUtilisateur = turnUtilisateur;
        this.turnSecret = turnSecret;
    }

    public ConfigDto config() {
        List<Map<String, Object>> serveurs = new ArrayList<>();
        List<String> stuns = decouper(stun);
        if (!stuns.isEmpty()) serveurs.add(Map.of("urls", stuns));
        List<String> turns = decouper(turnUrls);
        if (!turns.isEmpty()) {
            Map<String, Object> turn = new LinkedHashMap<>();
            turn.put("urls", turns);
            turn.put("username", turnUtilisateur);
            turn.put("credential", turnSecret);
            serveurs.add(turn);
        }
        return new ConfigDto(serveurs, SONNERIE_SECONDES);
    }

    @Transactional
    public AppelDto lancer(Utilisateur appelant, Long conversationId, Long alerteId, String type) {
        if (conversationId == null && alerteId == null) throw ApiException.requeteInvalide("Choisissez une conversation.");
        String genre = "audio".equals(type) ? "audio" : "video".equals(type) ? "video" : null;
        if (genre == null) throw ApiException.requeteInvalide("Type d'appel inconnu : audio ou video.");
        Conversation conversation = null;
        AlerteUrgence alerte = null;
        Utilisateur appele;
        if (alerteId != null) {
            alerte = urgences.pourAppel(appelant, alerteId);
            if (appelant.getRole() == Role.PATIENT) {
                // Le patient rappelle la personne qui suit son alerte.
                appele = alerte.getPrisEnChargePar();
                if (appele == null)
                    throw ApiException.conflit("Votre alerte n'est pas encore prise en charge : un opérateur va vous appeler.");
            } else {
                if (!urgences.estEquipe(appelant)) throw ApiException.interdit();
                appele = alerte.getPatient();
            }
        } else {
            if (appelant.getRole() != Role.PATIENT && appelant.getRole() != Role.MEDECIN) throw ApiException.interdit();
            conversation = conversations.pour(appelant, conversationId);
            appele = conversation.getPatient().getId().equals(appelant.getId())
                    ? conversation.getMedecin() : conversation.getPatient();
        }
        if (!appele.estActif())
            throw ApiException.conflit(appele.getNom() + " ne peut pas recevoir d'appel pour le moment.");
        expirer();
        if (!appels.actifsDe(appelant.getId(), ACTIFS).isEmpty())
            throw ApiException.conflit("Vous avez déjà un appel en cours. Raccrochez-le avant d'en lancer un autre.");
        if (!appels.actifsDe(appele.getId(), ACTIFS).isEmpty())
            throw ApiException.conflit(appele.getNom() + " est déjà en communication. Réessayez dans quelques minutes.");

        Appel appel = appels.save(new Appel(conversation, alerte, appelant, appele, genre));
        notifications.signaler(appele, "appel", evenement("entrant", appel, appele));
        notifications.signaler(appelant, "appel", evenement("sonnerie", appel, appelant));
        return AppelDto.pour(appel, appelant);
    }

    @Transactional(readOnly = true)
    public AppelDto detail(Utilisateur u, Long id) { return AppelDto.pour(participant(u, id), u); }

    /** Appel entrant encore en sonnerie (ex. page rechargée pendant la sonnerie). */
    @Transactional(readOnly = true)
    public List<AppelDto> actifs(Utilisateur u) {
        return appels.actifsDe(u.getId(), ACTIFS).stream().map(a -> AppelDto.pour(a, u)).toList();
    }

    @Transactional
    public AppelDto repondre(Utilisateur u, Long id, boolean accepte) {
        Appel appel = participant(u, id);
        if (!appel.getAppele().getId().equals(u.getId()))
            throw ApiException.interdit();
        if (appel.getStatut() != Statut.SONNERIE)
            throw ApiException.conflit(appel.getStatut() == Statut.EN_COURS
                    ? "Cet appel a déjà été décroché sur un autre appareil."
                    : "Cet appel est terminé.");
        if (accepte) {
            appel.decrocher();
            diffuser(appel, "accepte");
        } else {
            appel.terminer(Statut.REFUSE);
            diffuser(appel, "refuse");
            journal(appel);
        }
        return AppelDto.pour(appel, u);
    }

    /** Relais de signalisation WebRTC vers l'autre participant. */
    @Transactional(readOnly = true)
    public void signal(Utilisateur u, Long id, String type, Object donnees) {
        if (type == null || !SIGNAUX.contains(type)) throw ApiException.requeteInvalide("Signal inconnu.");
        Appel appel = participant(u, id);
        if (!appel.actif()) throw ApiException.conflit("Cet appel est terminé.");
        notifications.signaler(appel.autre(u), "appel-signal", new SignalDto(appel.getId(), type, donnees));
    }

    /** Raccrocher : annule une sonnerie (appelant), ou termine la communication. echec = connexion impossible. */
    @Transactional
    public AppelDto terminer(Utilisateur u, Long id, boolean echec) {
        Appel appel = participant(u, id);
        if (!appel.actif()) return AppelDto.pour(appel, u);
        if (appel.getStatut() == Statut.SONNERIE) {
            boolean appelant = appel.getAppelant().getId().equals(u.getId());
            appel.terminer(appelant ? Statut.ANNULE : Statut.REFUSE);
            if (appelant) notifierManque(appel);
        } else {
            appel.terminer(echec ? Statut.ECHEC : Statut.TERMINE);
        }
        diffuser(appel, "fin");
        journal(appel);
        return AppelDto.pour(appel, u);
    }

    /** Sonneries sans réponse → appel manqué ; communications oubliées (navigateurs fermés) → terminées. */
    @Scheduled(fixedDelay = 5_000, initialDelay = 10_000)
    @Transactional
    public void expirer() {
        Instant maintenant = Instant.now();
        for (Appel appel : appels.findByStatutInAndCreeLeBefore(Set.of(Statut.SONNERIE),
                maintenant.minusSeconds(SONNERIE_SECONDES))) {
            appel.terminer(Statut.MANQUE);
            notifierManque(appel);
            diffuser(appel, "fin");
            journal(appel);
        }
        for (Appel appel : appels.findByStatutInAndCreeLeBefore(Set.of(Statut.EN_COURS),
                maintenant.minus(Duration.ofHours(3)))) {
            appel.terminer(Statut.TERMINE);
            diffuser(appel, "fin");
            journal(appel);
        }
    }

    public boolean joignable(Long utilisateurId) { return diffuseur.estConnecte(utilisateurId); }

    /* ─────────────── interne ─────────────── */

    private void notifierManque(Appel appel) {
        String nom = appel.getAppelant().getNom();
        String libelle = "video".equals(appel.getType()) ? "vidéo" : "audio";
        if (appel.getAlerte() != null) {
            AlerteUrgence a = appel.getAlerte();
            boolean versPatient = appel.getAppele().getRole() == Role.PATIENT;
            notifications.notifierGroupe(appel.getAppele(), NotificationService.APPEL_URGENCE, a.getId(),
                    n -> n == 1 ? "Appel " + libelle + " manqué de " + nom : n + " appels manqués de " + nom,
                    versPatient ? "L'équipe d'urgence a essayé de vous joindre. Répondez dans le fil de votre alerte ou rappelez."
                                : "Le patient a essayé de vous rappeler au sujet de son alerte.",
                    (versPatient ? "urgence.html?id=" : "urgences.html?id=") + a.getId());
            return;
        }
        notifications.notifierGroupe(appel.getAppele(), NotificationService.APPEL, appel.getConversation().getId(),
                n -> n == 1 ? "Appel " + libelle + " manqué de " + nom : n + " appels manqués de " + nom,
                "Rappelez depuis la téléconsultation ou laissez un message.",
                "teleconsultation.html?conversation=" + appel.getConversation().getId());
    }

    private void journal(Appel appel) {
        String libelle = "video".equals(appel.getType()) ? "Appel vidéo" : "Appel audio";
        String texte = switch (appel.getStatut()) {
            case TERMINE -> libelle + " · " + duree(appel.dureeSecondes());
            case MANQUE -> libelle + " manqué";
            case ANNULE -> libelle + " sans réponse";
            case REFUSE -> libelle + " refusé";
            case ECHEC -> libelle + " interrompu (connexion impossible)";
            default -> libelle;
        };
        if (appel.getAlerte() != null) urgences.journaliserAppel(appel.getAlerte(), texte + " · " + appel.getAppelant().getNom());
        else conversations.journaliserAppel(appel.getConversation(), appel.getAppelant(), texte);
    }

    static String duree(long secondes) {
        if (secondes < 60) return secondes + " s";
        long h = secondes / 3600, m = (secondes % 3600) / 60, s = secondes % 60;
        return h > 0 ? String.format("%d h %02d min", h, m) : String.format("%d min %02d s", m, s);
    }

    private void diffuser(Appel appel, String nom) {
        notifications.signaler(appel.getAppelant(), "appel", evenement(nom, appel, appel.getAppelant()));
        notifications.signaler(appel.getAppele(), "appel", evenement(nom, appel, appel.getAppele()));
    }

    private static EvenementAppelDto evenement(String nom, Appel appel, Utilisateur vu) {
        return new EvenementAppelDto(nom, AppelDto.pour(appel, vu));
    }

    private Appel participant(Utilisateur u, Long id) {
        Appel appel = appels.findById(id).orElseThrow(() -> ApiException.introuvable("Appel"));
        if (!appel.participe(u)) throw ApiException.introuvable("Appel");
        return appel;
    }

    private static List<String> decouper(String valeur) {
        if (valeur == null || valeur.isBlank()) return List.of();
        return Arrays.stream(valeur.split(",")).map(String::trim).filter(v -> !v.isEmpty()).toList();
    }
}
