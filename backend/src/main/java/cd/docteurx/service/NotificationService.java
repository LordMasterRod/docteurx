package cd.docteurx.service;

import cd.docteurx.domain.Notification;
import cd.docteurx.domain.Role;
import cd.docteurx.domain.StatutOrdonnance;
import cd.docteurx.domain.StatutUrgence;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.AlerteUrgenceRepository;
import cd.docteurx.repository.NotificationRepository;
import cd.docteurx.repository.OrdonnanceRepository;
import cd.docteurx.repository.UtilisateurRepository;
import cd.docteurx.temps.EvenementTempsReel;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.NotificationDtos.EvenementNotificationDto;
import cd.docteurx.web.dto.NotificationDtos.ListeNotificationsDto;
import cd.docteurx.web.dto.NotificationDtos.NotificationDto;
import cd.docteurx.web.dto.NotificationDtos.ResumeDto;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * Centre de notifications : création, regroupement, lecture, compteurs,
 * et diffusion en temps réel vers les navigateurs connectés.
 */
@Service
public class NotificationService {

    /** Types de notification (valeur stockée et lue par le frontend). */
    public static final String MESSAGE = "CHAT";
    public static final String ORDONNANCE = "ORDONNANCE";
    public static final String RENDEZ_VOUS = "RENDEZ_VOUS";
    public static final String RAPPEL = "RAPPEL";
    public static final String COMMANDE = "COMMANDE";
    public static final String COMPTE = "COMPTE";
    public static final String VERIFICATION = "VERIFICATION";
    public static final String URGENCE = "URGENCE";
    /** Messages échangés sur une alerte (regroupés), distincts des changements de statut. */
    public static final String URGENCE_MESSAGE = "URGENCE_MSG";
    /** Appel audio ou vidéo manqué. */
    public static final String APPEL = "APPEL";
    /** Appel manqué lié à une alerte d'urgence (groupé par alerte). */
    public static final String APPEL_URGENCE = "APPEL_URG";
    /** Demande de consultation : diffusée aux médecins disponibles, puis réponse au patient. */
    public static final String DEMANDE = "DEMANDE";

    /** Filtres proposés dans l'historique. */
    private static final Map<String, List<String>> FILTRES = Map.of(
            "messages", List.of(MESSAGE, APPEL, DEMANDE),
            "ordonnances", List.of(ORDONNANCE),
            "rendez_vous", List.of(RENDEZ_VOUS, RAPPEL),
            "compte", List.of(COMPTE, VERIFICATION),
            "urgences", List.of(URGENCE, URGENCE_MESSAGE, APPEL_URGENCE),
            "commandes", List.of(COMMANDE));

    private final NotificationRepository notifications;
    private final UtilisateurRepository utilisateurs;
    private final OrdonnanceRepository ordonnances;
    private final AlerteUrgenceRepository urgences;
    private final ApplicationEventPublisher evenements;
    private final cd.docteurx.repository.OfficineRepository officines;
    private final cd.docteurx.repository.CommandeRepository commandes;

    public NotificationService(NotificationRepository notifications, UtilisateurRepository utilisateurs,
                               OrdonnanceRepository ordonnances, AlerteUrgenceRepository urgences,
                               ApplicationEventPublisher evenements,
                               cd.docteurx.repository.OfficineRepository officines,
                               cd.docteurx.repository.CommandeRepository commandes) {
        this.officines = officines;
        this.commandes = commandes;
        this.notifications = notifications;
        this.utilisateurs = utilisateurs;
        this.ordonnances = ordonnances;
        this.urgences = urgences;
        this.evenements = evenements;
    }

    /* ─────────────── Création ─────────────── */

    @Transactional
    public Notification notifier(Utilisateur destinataire, String type, String titre, String contenu,
                                 String lien, Long referenceId) {
        Notification n = notifications.save(new Notification(destinataire, type, titre,
                tronquer(contenu, 500), lien, referenceId));
        pousser(destinataire, n);
        return n;
    }

    /**
     * Regroupe les événements d'une même source tant que l'utilisateur ne les a pas lus :
     * « 3 nouveaux messages de Dr X » au lieu de trois notifications.
     */
    @Transactional
    public Notification notifierGroupe(Utilisateur destinataire, String type, Long referenceId,
                                       IntFunction<String> titre, String contenu, String lien) {
        // L'ancienne notification non lue est remplacée par une nouvelle, placée en tête de liste.
        int compteur = 1;
        Notification ancienne = null;
        var precedente = notifications
                .findFirstByDestinataireIdAndTypeAndReferenceIdAndLueLeIsNullOrderByCreeLeDesc(
                        destinataire.getId(), type, referenceId);
        if (precedente.isPresent()) {
            ancienne = precedente.get();
            compteur = ancienne.getCompteur() + 1;
            notifications.delete(ancienne);
        }
        Notification n = new Notification(destinataire, type, titre.apply(compteur),
                tronquer(contenu, 500), lien, referenceId);
        n.setCompteur(compteur);
        if (ancienne != null) n.reprendreEmail(ancienne);
        n = notifications.save(n);
        pousser(destinataire, n);
        return n;
    }

    /** Tous les administrateurs. */
    @Transactional
    public int notifierAdmins(String type, String titre, String contenu, String lien, Long referenceId) {
        var admins = utilisateurs.actifsDuRole(Role.ADMIN);
        admins.forEach(a -> notifier(a, type, titre, contenu, lien, referenceId));
        return admins.size();
    }

    /** Administrateurs et agents de l'autorité de contrôle : vérification des comptes professionnels. */
    @Transactional
    public int notifierVerificateurs(String type, String titre, String contenu, String lien, Long referenceId) {
        var l = new java.util.ArrayList<>(utilisateurs.actifsDuRole(Role.ADMIN));
        l.addAll(utilisateurs.actifsDuRole(Role.CONTROLEUR));
        l.forEach(a -> notifier(a, type, titre, contenu, lien, referenceId));
        return l.size();
    }

    /** Médecins dont le compte est validé (les comptes en attente ne reçoivent rien). */
    @Transactional
    public int notifierMedecinsActifs(String type, String titre, String contenu, String lien, Long referenceId) {
        var medecins = utilisateurs.medecinsActifs();
        medecins.forEach(m -> notifier(m, type, titre, contenu, lien, referenceId));
        return medecins.size();
    }

    /** Tous les comptes d'un rôle (utilisé pour les envois groupés aux patients). */
    @Transactional
    public int notifierRole(Role role, String type, String titre, String contenu, String lien) {
        if (role == Role.MEDECIN) return notifierMedecinsActifs(type, titre, contenu, lien, null);
        var destinataires = utilisateurs.actifsDuRole(role);
        destinataires.forEach(u -> notifier(u, type, titre, contenu, lien, null));
        return destinataires.size();
    }

    /** Signal temps réel sans notification enregistrée (ex. rafraîchir une conversation ouverte). */
    public void signaler(Utilisateur destinataire, String nom, Object donnees) {
        evenements.publishEvent(new EvenementTempsReel(destinataire.getId(), nom, donnees));
    }

    private void pousser(Utilisateur destinataire, Notification n) {
        long nonLues = notifications.countByDestinataireIdAndLueLeIsNull(destinataire.getId());
        evenements.publishEvent(new EvenementTempsReel(destinataire.getId(), "notification",
                new EvenementNotificationDto(NotificationDto.de(n), nonLues)));
    }

    /* ─────────────── Lecture ─────────────── */

    @Transactional(readOnly = true)
    public ListeNotificationsDto lister(Utilisateur destinataire) {
        return lister(destinataire, null, null, false, 20);
    }

    @Transactional(readOnly = true)
    public ListeNotificationsDto lister(Utilisateur destinataire, Long avant, String filtre,
                                        boolean nonLuesSeulement, int limite) {
        int taille = Math.max(1, Math.min(limite, 50));
        List<String> types = filtre == null || filtre.isBlank() || filtre.equals("toutes")
                ? null : FILTRES.get(filtre);
        if (filtre != null && !filtre.isBlank() && !filtre.equals("toutes") && types == null)
            throw ApiException.requeteInvalide("Filtre inconnu : " + filtre);
        List<Notification> page = notifications.page(destinataire.getId(),
                avant == null ? Long.MAX_VALUE : avant,
                types == null, types == null ? List.of("-") : types,
                nonLuesSeulement, PageRequest.of(0, taille + 1));
        boolean suite = page.size() > taille;
        return new ListeNotificationsDto(
                notifications.countByDestinataireIdAndLueLeIsNull(destinataire.getId()),
                page.stream().limit(taille).map(NotificationDto::de).toList(),
                suite);
    }

    @Transactional(readOnly = true)
    public ResumeDto resume(Utilisateur u) {
        boolean soignant = u.getRole() == Role.ADMIN || (u.getRole() == Role.MEDECIN && u.estActif());
        return new ResumeDto(
                notifications.countByDestinataireIdAndLueLeIsNull(u.getId()),
                notifications.countByDestinataireIdAndTypeAndLueLeIsNull(u.getId(), MESSAGE),
                soignant ? ordonnances.countByStatut(StatutOrdonnance.EN_ATTENTE) : 0,
                u.getRole() == Role.ADMIN || u.getRole() == Role.CONTROLEUR ? utilisateurs.compterMedecinsEnAttente() : 0,
                soignant || (u.getRole() == Role.URGENTISTE && u.estActif()) ? urgences.countByStatut(StatutUrgence.OUVERTE) : 0,
                u.getStatut().code(),
                u.getRole() == Role.PHARMACIEN ? officines.findByPharmacienId(u.getId())
                        .map(o -> commandes.countByOfficineIdAndStatutIn(o.getId(), java.util.Set.of("a_confirmer", "en_preparation")))
                        .orElse(0L) : 0, 0);
    }

    @Transactional
    public void marquerLue(Utilisateur destinataire, Long id) {
        Notification notification = notifications.findByIdAndDestinataireId(id, destinataire.getId())
                .orElseThrow(() -> ApiException.introuvable("Notification"));
        notification.marquerLue();
    }

    @Transactional
    public void marquerToutesLues(Utilisateur destinataire) {
        notifications.marquerToutesLues(destinataire.getId(), Instant.now());
    }

    @Transactional
    public void marquerMessagesLus(Utilisateur destinataire, Long conversationId) {
        notifications.marquerReferenceLue(destinataire.getId(), MESSAGE, conversationId, Instant.now());
    }

    @Transactional
    public void marquerReferenceLue(Utilisateur destinataire, String type, Long referenceId) {
        notifications.marquerReferenceLue(destinataire.getId(), type, referenceId, Instant.now());
    }

    /** Destinataires déjà prévenus pour une référence (ex. médecins alertés d'une demande). */
    @Transactional(readOnly = true)
    public List<Long> destinatairesDe(String type, Long referenceId) {
        return notifications.destinatairesDe(type, referenceId);
    }

    /** La notification n'a plus d'objet (demande prise par un confrère, annulée…) : retirée des non lues. */
    @Transactional
    public void retirerPourTous(String type, Long referenceId, Long sauf) {
        notifications.marquerReferenceLuePourTous(type, referenceId, sauf == null ? -1L : sauf, Instant.now());
    }

    @Transactional(readOnly = true)
    public long messagesNonLus(Utilisateur destinataire, Long conversationId) {
        return notifications.findFirstByDestinataireIdAndTypeAndReferenceIdAndLueLeIsNullOrderByCreeLeDesc(
                destinataire.getId(), MESSAGE, conversationId).map(Notification::getCompteur).orElse(0);
    }

    static String tronquer(String texte, int max) {
        if (texte == null) return "";
        String t = texte.replaceAll("\\s+", " ").trim();
        return t.length() <= max ? t : t.substring(0, max - 1).trim() + "…";
    }

    /** Extrait court d'un message pour l'aperçu d'une notification. */
    public static String extrait(String texte) { return tronquer(texte, 140); }
}
