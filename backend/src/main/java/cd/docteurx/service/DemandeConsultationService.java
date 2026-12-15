package cd.docteurx.service;

import cd.docteurx.domain.Conversation;
import cd.docteurx.domain.DemandeConsultation;
import cd.docteurx.domain.Medecin;
import cd.docteurx.domain.MessageChat;
import cd.docteurx.domain.Ordonnance;
import cd.docteurx.domain.Role;
import cd.docteurx.domain.Specialites;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.ConversationRepository;
import cd.docteurx.repository.DemandeConsultationRepository;
import cd.docteurx.repository.MedecinRepository;
import cd.docteurx.repository.MessageChatRepository;
import cd.docteurx.repository.OrdonnanceRepository;
import cd.docteurx.repository.UtilisateurRepository;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.ConversationDtos.SignalConversationDto;
import cd.docteurx.web.dto.DemandeDtos.DemandeDto;
import cd.docteurx.web.dto.DemandeDtos.NouvelleDemandeRequete;
import cd.docteurx.web.dto.DemandeDtos.SignalDemandeDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Mise en relation patient → médecin sans choix du médecin :
 * la demande est diffusée aux médecins disponibles, le premier qui accepte ouvre la conversation.
 */
@Service
public class DemandeConsultationService {

    private static final Logger LOG = LoggerFactory.getLogger(DemandeConsultationService.class);
    public static final String GENERALISTE = "Médecine générale";

    private final DemandeConsultationRepository demandes;
    private final MedecinRepository medecins;
    private final UtilisateurRepository utilisateurs;
    private final ConversationRepository conversations;
    private final MessageChatRepository messages;
    private final OrdonnanceRepository ordonnances;
    private final NotificationService notifications;
    private final PresenceMedecins presence;
    private final AuditService audit;
    private final Duration expiration;

    public DemandeConsultationService(DemandeConsultationRepository demandes, MedecinRepository medecins,
                                      UtilisateurRepository utilisateurs, ConversationRepository conversations,
                                      MessageChatRepository messages, OrdonnanceRepository ordonnances,
                                      NotificationService notifications, PresenceMedecins presence, AuditService audit,
                                      @Value("${docteurx.demandes.expiration-heures:24}") long expirationHeures) {
        this.demandes = demandes;
        this.medecins = medecins;
        this.utilisateurs = utilisateurs;
        this.conversations = conversations;
        this.messages = messages;
        this.ordonnances = ordonnances;
        this.notifications = notifications;
        this.presence = presence;
        this.audit = audit;
        this.expiration = Duration.ofHours(Math.max(1, expirationHeures));
    }

    /* ─────────────── Patient ─────────────── */

    @Transactional
    public DemandeDto creer(Utilisateur session, NouvelleDemandeRequete r) {
        Utilisateur patient = utilisateurs.findById(session.getId()).orElseThrow(ApiException::nonAuthentifie);
        if (patient.getConsentementSanteLe() == null)
            throw new ApiException(HttpStatus.PRECONDITION_REQUIRED,
                    "Donnez votre consentement au traitement de vos données de santé avant de demander une consultation.");
        if (r.dateNaissance() != null || r.sexe() != null)
            patient.setIdentite(AuthService.dateNaissance(r.dateNaissance(), false), AuthService.sexe(r.sexe(), false));
        if (!patient.identiteComplete())
            throw ApiException.requeteInvalide("Indiquez votre date de naissance et votre sexe : le médecin en a besoin pour vous soigner.");
        demandes.findFirstByPatientIdAndStatutOrderByCreeLeDesc(patient.getId(), DemandeConsultation.EN_ATTENTE)
                .ifPresent(d -> { throw ApiException.conflit("Vous avez déjà une demande en attente : un médecin va la prendre en charge."); });

        String specialite = r.specialite() == null || r.specialite().isBlank() ? null : r.specialite().trim();
        if (specialite != null && !Specialites.valide(specialite)) throw ApiException.requeteInvalide("Spécialité inconnue.");
        String motif = r.motif() == null ? "" : r.motif().trim().replaceAll("[\\t ]+", " ");
        if (motif.length() < 5) throw ApiException.requeteInvalide("Décrivez en quelques mots la raison de votre demande.");
        if (motif.length() > 1000) throw ApiException.requeteInvalide("Motif trop long (1 000 caractères au plus).");
        Long ordonnanceId = null;
        if (r.ordonnanceId() != null) {
            Ordonnance o = ordonnances.findById(r.ordonnanceId())
                    .filter(x -> x.getPatient() != null && x.getPatient().getId().equals(patient.getId()))
                    .orElseThrow(() -> ApiException.introuvable("Pré-diagnostic"));
            ordonnanceId = o.getId();
            if (specialite == null && Specialites.valide(o.getSpecialite())) specialite = o.getSpecialite();
        }

        DemandeConsultation d = demandes.save(new DemandeConsultation(patient, specialite, motif, ordonnanceId));
        Cibles cibles = cibles(specialite);
        String titre = "Demande de consultation" + (specialite == null ? "" : " · " + specialite);
        String profil = profil(patient);
        for (Utilisateur m : cibles.medecins()) {
            notifications.notifier(m, NotificationService.DEMANDE, titre,
                    profil + " · « " + NotificationService.extrait(motif) + " »",
                    "teleconsultation.html?demande=" + d.getId(), d.getId());
            notifications.signaler(m, "demande", new SignalDemandeDto(d.getId(), "nouvelle", null));
        }
        d.prevenus(cibles.medecins().size(), cibles.enLigne());
        LOG.info("Demande de consultation {} ({}) : {} médecin(s) prévenu(s), en ligne : {}",
                d.getId(), specialite == null ? "toute spécialité" : specialite, cibles.medecins().size(), cibles.enLigne());
        return dto(d, patient);
    }

    @Transactional(readOnly = true)
    public List<DemandeDto> miennes(Utilisateur patient) {
        return demandes.findTop10ByPatientIdOrderByCreeLeDesc(patient.getId()).stream().map(d -> dto(d, patient)).toList();
    }

    @Transactional
    public DemandeDto annuler(Utilisateur patient, Long id) {
        DemandeConsultation d = demandes.findById(id)
                .filter(x -> x.getPatient().getId().equals(patient.getId()))
                .orElseThrow(() -> ApiException.introuvable("Demande"));
        if (!d.enAttente()) throw ApiException.conflit("Cette demande n'est plus en attente.");
        d.clore(DemandeConsultation.ANNULEE);
        retirer(d, null, "annulee");
        return dto(d, patient);
    }

    /* ─────────────── Médecin ─────────────── */

    /** Demandes que ce médecin peut prendre : sa spécialité, « toute spécialité », ou celles dont il a été prévenu. */
    @Transactional(readOnly = true)
    public List<DemandeDto> enAttentePour(Utilisateur medecin) {
        exigerMedecinActif(medecin);
        String saSpecialite = medecins.findByUtilisateurId(medecin.getId()).map(Medecin::getSpecialite).orElse(null);
        List<DemandeDto> liste = new ArrayList<>();
        for (DemandeConsultation d : demandes.findByStatutOrderByCreeLeAsc(DemandeConsultation.EN_ATTENTE))
            if (visible(d, medecin, saSpecialite)) liste.add(dto(d, medecin));
        return liste;
    }

    @Transactional(readOnly = true)
    public long compterPour(Utilisateur medecin) {
        if (medecin.getRole() != Role.MEDECIN || !medecin.estActif()) return 0;
        String saSpecialite = medecins.findByUtilisateurId(medecin.getId()).map(Medecin::getSpecialite).orElse(null);
        return demandes.findByStatutOrderByCreeLeAsc(DemandeConsultation.EN_ATTENTE).stream()
                .filter(d -> visible(d, medecin, saSpecialite)).count();
    }

    @Transactional(readOnly = true)
    public DemandeDto une(Utilisateur u, Long id) {
        DemandeConsultation d = demandes.findById(id).orElseThrow(() -> ApiException.introuvable("Demande"));
        if (u.getRole() == Role.PATIENT) {
            if (!d.getPatient().getId().equals(u.getId())) throw ApiException.introuvable("Demande");
        } else {
            exigerMedecinActif(u);
            boolean sienne = d.getMedecin() != null && d.getMedecin().getId().equals(u.getId());
            String sp = medecins.findByUtilisateurId(u.getId()).map(Medecin::getSpecialite).orElse(null);
            if (!sienne && !(d.enAttente() && visible(d, u, sp))) throw ApiException.introuvable("Demande");
        }
        return dto(d, u);
    }

    /**
     * Acceptation : la première réussit, les suivantes reçoivent 409.
     * La conversation patient ↔ médecin est créée (ou reprise) et le motif y devient le premier message.
     */
    @Transactional
    public DemandeDto accepter(Utilisateur session, Long id) {
        Utilisateur medecin = utilisateurs.findById(session.getId()).orElseThrow(ApiException::nonAuthentifie);
        exigerMedecinActif(medecin);
        DemandeConsultation avant = demandes.findById(id).orElseThrow(() -> ApiException.introuvable("Demande"));
        String sp = medecins.findByUtilisateurId(medecin.getId()).map(Medecin::getSpecialite).orElse(null);
        if (avant.enAttente() && !visible(avant, medecin, sp)) throw ApiException.introuvable("Demande");
        if (demandes.prendre(id, medecin, Instant.now()) == 0) {
            DemandeConsultation d = demandes.findById(id).orElseThrow(() -> ApiException.introuvable("Demande"));
            if (DemandeConsultation.ACCEPTEE.equals(d.getStatut()) && d.getMedecin() != null && d.getMedecin().getId().equals(medecin.getId()))
                return dto(d, medecin); // double clic du même médecin
            throw ApiException.conflit(switch (d.getStatut()) {
                case DemandeConsultation.ACCEPTEE -> "Un autre médecin a déjà pris en charge cette demande.";
                case DemandeConsultation.ANNULEE -> "Le patient a annulé cette demande.";
                default -> "Cette demande a expiré.";
            });
        }
        // La mise à jour atomique a vidé le contexte de persistance : on recharge les entités.
        DemandeConsultation d = demandes.findById(id).orElseThrow();
        final Utilisateur med = d.getMedecin();
        Utilisateur patient = d.getPatient();
        Conversation c = conversations.findByPatientIdAndMedecinId(patient.getId(), med.getId())
                .orElseGet(() -> conversations.save(new Conversation(patient, med)));
        d.lier(c);

        MessageChat systeme = new MessageChat(c, med, med.getNom() + " a accepté votre demande de consultation"
                + (d.getSpecialite() == null ? "" : " (" + d.getSpecialite() + ")") + ".");
        systeme.setGenre("systeme");
        messages.save(systeme);
        String premier = d.getMotif() + (d.getOrdonnanceId() == null ? "" : "\n\nPré-diagnostic joint : dossier n° " + d.getOrdonnanceId());
        messages.save(new MessageChat(c, patient, premier));
        c.actualiserActivite(Instant.now());

        notifications.notifier(patient, NotificationService.DEMANDE, med.getNom() + " a accepté votre demande",
                "Votre médecin vous attend dans la messagerie privée.",
                "teleconsultation.html?conversation=" + c.getId(), d.getId());
        notifications.signaler(patient, "demande", new SignalDemandeDto(d.getId(), "acceptee", c.getId()));
        notifications.signaler(patient, "conversation", new SignalConversationDto(c.getId(), "message"));
        notifications.marquerReferenceLue(med, NotificationService.DEMANDE, d.getId());
        retirer(d, med.getId(), "prise");
        audit.noter(med, "demande_acceptee", "demande", d.getId(),
                "Demande de consultation de " + patient.getNom() + " acceptée");
        return dto(d, med);
    }

    /* ─────────────── Expiration ─────────────── */

    /** Toutes les 5 minutes : une demande restée sans réponse trop longtemps est close, le patient est prévenu. */
    @Scheduled(fixedDelay = 300_000, initialDelay = 60_000)
    @Transactional
    public void expirer() {
        for (DemandeConsultation d : demandes.findByStatutAndCreeLeBefore(DemandeConsultation.EN_ATTENTE, Instant.now().minus(expiration))) {
            d.clore(DemandeConsultation.EXPIREE);
            retirer(d, null, "expiree");
            notifications.notifier(d.getPatient(), NotificationService.DEMANDE, "Aucun médecin n'a pu répondre à votre demande",
                    "Renvoyez-la quand vous voulez, ou utilisez la page Urgence si votre état s'aggrave.",
                    "teleconsultation.html", d.getId());
            notifications.signaler(d.getPatient(), "demande", new SignalDemandeDto(d.getId(), "expiree", null));
        }
    }

    /* ─────────────── Interne ─────────────── */

    private record Cibles(List<Utilisateur> medecins, boolean enLigne) { }

    /**
     * Médecins à prévenir, du plus ciblé au plus large :
     * disponibles de la spécialité → disponibles en médecine générale → toute la spécialité (prévenus par e-mail)
     * → tous les médecins validés.
     */
    private Cibles cibles(String specialite) {
        List<Medecin> actifs = medecins.findAll().stream()
                .filter(m -> m.getUtilisateur() != null && m.getUtilisateur().getRole() == Role.MEDECIN && m.getUtilisateur().estActif())
                .toList();
        List<Medecin> dispo = actifs.stream().filter(m -> "disponible".equals(presence.etat(m).statut())).toList();
        List<Medecin> l = dispo.stream().filter(m -> specialite == null || specialite.equals(m.getSpecialite())).toList();
        if (l.isEmpty() && specialite != null) l = dispo.stream().filter(m -> GENERALISTE.equals(m.getSpecialite())).toList();
        if (!l.isEmpty()) return new Cibles(utilisateursDe(l), true);
        l = actifs.stream().filter(m -> specialite == null || specialite.equals(m.getSpecialite())).toList();
        if (l.isEmpty()) l = actifs;
        return new Cibles(utilisateursDe(l), false);
    }

    private static List<Utilisateur> utilisateursDe(List<Medecin> l) {
        Set<Utilisateur> s = new LinkedHashSet<>();
        l.forEach(m -> s.add(m.getUtilisateur()));
        return List.copyOf(s);
    }

    private boolean visible(DemandeConsultation d, Utilisateur medecin, String saSpecialite) {
        if (d.getSpecialite() == null || Objects.equals(d.getSpecialite(), saSpecialite)) return true;
        return notifications.destinatairesDe(NotificationService.DEMANDE, d.getId()).contains(medecin.getId());
    }

    /** La demande n'est plus disponible : les médecins prévenus la voient disparaître, leur notification est retirée. */
    private void retirer(DemandeConsultation d, Long sauf, String evenement) {
        Set<Long> ids = new LinkedHashSet<>(notifications.destinatairesDe(NotificationService.DEMANDE, d.getId()));
        ids.remove(d.getPatient().getId());
        notifications.retirerPourTous(NotificationService.DEMANDE, d.getId(), d.getPatient().getId());
        utilisateurs.medecinsActifs().forEach(m -> ids.add(m.getId()));
        for (Long uid : ids) {
            if (uid.equals(sauf)) continue;
            utilisateurs.findById(uid).ifPresent(u ->
                    notifications.signaler(u, "demande", new SignalDemandeDto(d.getId(), evenement, null)));
        }
    }

    private static void exigerMedecinActif(Utilisateur u) {
        if (u.getRole() != Role.MEDECIN) throw ApiException.interdit();
        if (!u.estActif()) throw new ApiException(HttpStatus.FORBIDDEN,
                "Votre compte doit être validé par l'autorité de contrôle avant de recevoir des patients.");
    }

    /** « Homme, 32 ans » : ce que voient les médecins avant d'accepter. */
    static String profil(Utilisateur p) {
        String sexe = "F".equals(p.getSexe()) ? "Femme" : "M".equals(p.getSexe()) ? "Homme" : "Patient";
        String age = age(p.getDateNaissance());
        return age == null ? sexe : sexe + ", " + age;
    }

    public static String age(LocalDate naissance) {
        if (naissance == null) return null;
        LocalDate auj = LocalDate.now(ZoneId.of("Africa/Kinshasa"));
        Period p = Period.between(naissance, auj);
        if (p.getYears() >= 2) return p.getYears() + " ans";
        long mois = p.toTotalMonths();
        if (mois >= 1) return mois + " mois";
        return Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(naissance, auj)) + " jours";
    }

    private DemandeDto dto(DemandeConsultation d, Utilisateur lecteur) {
        boolean vuePatient = lecteur.getRole() == Role.PATIENT;
        boolean sienne = d.getMedecin() != null && d.getMedecin().getId().equals(lecteur.getId());
        Utilisateur p = d.getPatient();
        return new DemandeDto(d.getId(), d.getStatut(), d.getSpecialite(), d.getMotif(), d.getOrdonnanceId(),
                d.getCreeLe(), d.getPriseLe(),
                d.getMedecin() == null || (!vuePatient && !sienne) ? null : d.getMedecin().getNom(),
                d.getConversation() == null || (!vuePatient && !sienne) ? null : d.getConversation().getId(),
                vuePatient ? d.getMedecinsPrevenus() : null, vuePatient ? d.isMedecinsEnLigne() : null,
                vuePatient ? null : (sienne ? p.getNom() : null),
                vuePatient ? null : age(p.getDateNaissance()), vuePatient ? null : p.getSexe());
    }
}
