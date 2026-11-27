package cd.docteurx.service;

import cd.docteurx.domain.AlerteUrgence;
import cd.docteurx.domain.MessageUrgence;
import cd.docteurx.domain.Role;
import cd.docteurx.domain.StatutUrgence;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.AlerteUrgenceRepository;
import cd.docteurx.repository.MessageUrgenceRepository;
import cd.docteurx.repository.UtilisateurRepository;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.UrgenceDtos.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Régulation des urgences.
 * <ol>
 *   <li>Le patient signale : l'alerte part aux opérateurs de régulation (rôle URGENTISTE) en garde.</li>
 *   <li>Sans opérateur en garde, ou sans prise en charge après le délai de relais (2 min par défaut),
 *       elle est relayée à l'équipe médicale (médecins validés et administrateurs).</li>
 *   <li>L'opérateur prend en charge, échange avec le patient, l'appelle, enregistre l'ambulance qu'il a
 *       engagée auprès d'un service réel et chaque étape de son trajet, puis clôture.</li>
 * </ol>
 * Aucune ambulance n'est jamais annoncée au patient sans action d'un opérateur.
 */
@Service
public class UrgenceService {

    private static final Map<String, Set<String>> ETAPES_SUIVANTES = Map.of(
            "", Set.of("engagee"),
            "engagee", Set.of("sur_place", "annulee"),
            "sur_place", Set.of("transport", "annulee"),
            "transport", Set.of("arrivee"),
            "annulee", Set.of("engagee"),
            "arrivee", Set.of());
    private static final Duration DELAI_AUDIT_CONSULTATION = Duration.ofMinutes(10);

    private final AlerteUrgenceRepository alertes;
    private final MessageUrgenceRepository messages;
    private final UtilisateurRepository utilisateurs;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Duration delaiRelais;
    private final Map<String, Instant> consultationsTracees = new ConcurrentHashMap<>();

    public UrgenceService(AlerteUrgenceRepository alertes, MessageUrgenceRepository messages,
                          UtilisateurRepository utilisateurs, NotificationService notifications, AuditService audit,
                          @Value("${docteurx.urgences.relais-secondes:120}") long relaisSecondes) {
        this.alertes = alertes;
        this.messages = messages;
        this.utilisateurs = utilisateurs;
        this.notifications = notifications;
        this.audit = audit;
        this.delaiRelais = Duration.ofSeconds(Math.max(5, relaisSecondes));
    }

    public long delaiRelaisSecondes() { return delaiRelais.getSeconds(); }

    /* ─────────────── Patient ─────────────── */

    @Transactional
    public DetailAlerteDto signaler(Utilisateur patient, NouvelleAlerteRequete r) {
        String situation = texte(r.situation(), 80, "La situation");
        if (situation == null) throw ApiException.requeteInvalide("Choisissez ou décrivez la situation d'urgence.");
        String description = texte(r.description(), 1000, "La description");
        String telephone = AuthService.telephoneOptionnel(r.telephone());
        if (telephone == null && patient.getTelephone() != null) telephone = patient.getTelephone();
        if (telephone == null) throw ApiException.requeteInvalide("Indiquez un numéro sur lequel l'équipe peut vous rappeler.");
        String adresse = texte(r.adresse(), 300, "L'adresse");
        Double lat = r.latitude(), lon = r.longitude();
        if (lat != null && (lat < -90 || lat > 90) || lon != null && (lon < -180 || lon > 180))
            throw ApiException.requeteInvalide("Position invalide.");
        if (lat == null ^ lon == null) throw ApiException.requeteInvalide("Position incomplète.");
        if (adresse == null && lat == null)
            throw ApiException.requeteInvalide("Indiquez votre adresse ou un point de repère, ou partagez votre position.");
        String source = "pre_diagnostic".equals(r.source()) ? "pre_diagnostic" : "urgence";

        AlerteUrgence a = alertes.save(new AlerteUrgence(patient, situation, description, telephone, adresse, lat, lon, source));
        messages.save(new MessageUrgence(a, null,
                "Alerte transmise à l'équipe d'urgence. Restez joignable au " + telephone + " : un opérateur va vous répondre ou vous appeler."));
        String contenu = patient.getNom() + " — " + situation + (adresse == null ? "" : " · " + adresse) + " · Tél. " + telephone;
        List<Utilisateur> enGarde = utilisateurs.operateursEnGarde();
        if (enGarde.isEmpty()) {
            // Personne en garde : l'équipe médicale est alertée tout de suite.
            a.relayer();
            for (Utilisateur s : renfort())
                notifications.notifier(s, NotificationService.URGENCE, "Urgence signalée", contenu, "urgences.html?id=" + a.getId(), a.getId());
        } else {
            for (Utilisateur s : enGarde)
                notifications.notifier(s, NotificationService.URGENCE, "Urgence signalée", contenu, "urgences.html?id=" + a.getId(), a.getId());
        }
        diffuser(a);
        return detailInterne(a);
    }

    @Transactional(readOnly = true)
    public List<AlerteDto> miennes(Utilisateur patient) {
        return alertes.findByPatientIdOrderByCreeLeDesc(patient.getId()).stream().map(AlerteDto::de).toList();
    }

    /* ─────────────── Équipe ─────────────── */

    /** File de l'équipe : ouvertes, puis prises en charge ; ou les 100 dernières si « toutes ». */
    @Transactional(readOnly = true)
    public List<AlerteDto> file(String filtre) {
        if ("toutes".equals(filtre))
            return alertes.findTop100ByOrderByCreeLeDesc().stream().map(AlerteDto::de).toList();
        return alertes.findByStatutInOrderByCreeLeDesc(Set.of(StatutUrgence.OUVERTE, StatutUrgence.PRISE_EN_CHARGE))
                .stream().sorted((x, y) -> Integer.compare(x.getStatut().ordinal(), y.getStatut().ordinal()))
                .map(AlerteDto::de).toList();
    }

    @Transactional
    public DetailAlerteDto detail(Utilisateur u, Long id) {
        AlerteUrgence a = accessible(u, id);
        notifications.marquerReferenceLue(u, NotificationService.URGENCE, a.getId());
        notifications.marquerReferenceLue(u, NotificationService.URGENCE_MESSAGE, a.getId());
        if (estEquipe(u)) tracerConsultation(u, a);
        return detailInterne(a);
    }

    @Transactional
    public DetailAlerteDto ecrire(Utilisateur u, Long id, MessageRequete r) {
        AlerteUrgence a = accessible(u, id);
        if (a.getStatut() == StatutUrgence.CLOTUREE) throw ApiException.conflit("Cette alerte est clôturée.");
        String contenu = texte(r == null ? null : r.contenu(), 2000, "Le message");
        if (contenu == null) throw ApiException.requeteInvalide("Écrivez un message avant de l'envoyer.");
        boolean equipe = estEquipe(u);
        // Le premier membre de l'équipe qui répond prend l'alerte en charge.
        if (equipe && a.getStatut() == StatutUrgence.OUVERTE) prendre(a, u);
        messages.save(new MessageUrgence(a, u, contenu));
        a.toucher();
        if (equipe) {
            notifications.notifierGroupe(a.getPatient(), NotificationService.URGENCE_MESSAGE, a.getId(),
                    n -> n == 1 ? "Réponse de l'équipe d'urgence" : n + " messages de l'équipe d'urgence",
                    u.getNom() + " : " + NotificationService.extrait(contenu), "urgence.html?id=" + a.getId());
        } else {
            for (Utilisateur dest : destinatairesPatient(a))
                notifications.notifierGroupe(dest, NotificationService.URGENCE_MESSAGE, a.getId(),
                        n -> n == 1 ? "Message de " + a.getPatient().getNom() : n + " messages de " + a.getPatient().getNom(),
                        NotificationService.extrait(contenu), "urgences.html?id=" + a.getId());
        }
        diffuser(a);
        return detailInterne(a);
    }

    @Transactional
    public DetailAlerteDto prendreEnCharge(Utilisateur u, Long id) {
        AlerteUrgence a = accessible(u, id);
        if (a.getStatut() != StatutUrgence.OUVERTE)
            throw ApiException.conflit(a.getStatut() == StatutUrgence.CLOTUREE ? "Cette alerte est clôturée."
                    : "Déjà prise en charge par " + a.getPrisEnChargePar().getNom() + ".");
        prendre(a, u);
        diffuser(a);
        return detailInterne(a);
    }

    /**
     * Enregistre une étape de l'ambulance. À n'utiliser qu'après confirmation par le service d'ambulance :
     * le patient est notifié de chaque étape.
     */
    @Transactional
    public DetailAlerteDto ambulance(Utilisateur u, Long id, AmbulanceRequete r) {
        AlerteUrgence a = accessible(u, id);
        if (!estEquipe(u)) throw ApiException.interdit();
        if (a.getStatut() == StatutUrgence.CLOTUREE) throw ApiException.conflit("Cette alerte est clôturée.");
        String etape = r == null || r.etape() == null ? "" : r.etape().trim();
        String actuelle = a.getAmbulanceEtape() == null ? "" : a.getAmbulanceEtape();
        if (!ETAPES_SUIVANTES.getOrDefault(actuelle, Set.of()).contains(etape))
            throw ApiException.conflit(actuelle.isEmpty() ? "Commencez par engager une ambulance."
                    : "Étape impossible après « " + libelleEtape(actuelle) + " ».");
        String service = texte(r.service(), 120, "Le service d'ambulance");
        String vehicule = texte(r.vehicule(), 80, "Le véhicule");
        String telephone = AuthService.telephoneOptionnel(r.telephone());
        String destination = texte(r.destination(), 200, "La destination");
        String note = texte(r.note(), 300, "La note");
        if ("engagee".equals(etape) && service == null)
            throw ApiException.requeteInvalide("Indiquez le service d'ambulance qui a confirmé l'envoi.");
        if ("transport".equals(etape) && destination == null && a.getAmbulanceDestination() == null)
            throw ApiException.requeteInvalide("Indiquez l'hôpital ou la structure de destination.");
        if (a.getStatut() == StatutUrgence.OUVERTE) prendre(a, u);
        if ("engagee".equals(etape) && "annulee".equals(actuelle)) {
            a.ambulance(etape, service, vehicule, telephone, null);
        } else {
            a.ambulance(etape, service, vehicule, telephone, destination);
        }
        String texte = switch (etape) {
            case "engagee" -> "Ambulance en route : " + a.getAmbulanceService()
                    + (a.getAmbulanceVehicule() == null ? "" : " (" + a.getAmbulanceVehicule() + ")")
                    + (a.getAmbulanceTelephone() == null ? "" : ". Contact de l'équipage : " + a.getAmbulanceTelephone())
                    + ". Restez à l'adresse indiquée et gardez votre téléphone allumé.";
            case "sur_place" -> "L'ambulance est arrivée sur place.";
            case "transport" -> "Transport en cours vers " + a.getAmbulanceDestination() + ".";
            case "arrivee" -> "Arrivée à " + a.getAmbulanceDestination() + ".";
            case "annulee" -> "L'envoi de l'ambulance est annulé" + (note == null ? "." : " : " + note);
            default -> etape;
        };
        messages.save(new MessageUrgence(a, null, texte));
        notifications.notifier(a.getPatient(), NotificationService.URGENCE, titreEtape(etape), texte,
                "urgence.html?id=" + a.getId(), a.getId());
        audit.noter(u, AuditService.URGENCE_AMBULANCE, "urgence", a.getId(), libelleEtape(etape)
                + (service == null ? "" : " · " + service) + (destination == null ? "" : " → " + destination));
        diffuser(a);
        return detailInterne(a);
    }

    /** Clôture par l'équipe, ou annulation par le patient lui-même. */
    @Transactional
    public DetailAlerteDto cloturer(Utilisateur u, Long id, ClotureRequete r) {
        AlerteUrgence a = accessible(u, id);
        if (a.getStatut() == StatutUrgence.CLOTUREE) throw ApiException.conflit("Cette alerte est déjà clôturée.");
        String note = texte(r == null ? null : r.note(), 500, "La note");
        boolean equipe = estEquipe(u);
        if (equipe && note == null)
            throw ApiException.requeteInvalide("Indiquez l'issue de la prise en charge (note envoyée au patient).");
        if (equipe && ("engagee".equals(a.getAmbulanceEtape()) || "sur_place".equals(a.getAmbulanceEtape())
                || "transport".equals(a.getAmbulanceEtape())))
            throw ApiException.conflit("Une ambulance est encore en intervention : enregistrez son arrivée ou son annulation avant de clôturer.");
        a.cloturer(note);
        messages.save(new MessageUrgence(a, null, equipe
                ? "Alerte clôturée par " + u.getNom() + " : " + note
                : "Alerte annulée par le patient."));
        if (equipe) {
            notifications.notifier(a.getPatient(), NotificationService.URGENCE, "Alerte clôturée", note,
                    "urgence.html?id=" + a.getId(), a.getId());
            audit.noter(u, AuditService.URGENCE_CLOTUREE, "urgence", a.getId(), note);
        } else {
            for (Utilisateur s : destinatairesPatient(a))
                notifications.notifier(s, NotificationService.URGENCE, "Alerte annulée par le patient",
                        a.getPatient().getNom() + " — " + a.getSituation(), "urgences.html?id=" + a.getId(), a.getId());
        }
        for (Utilisateur s : equipe()) notifications.marquerReferenceLue(s, NotificationService.URGENCE, a.getId());
        diffuser(a);
        return detailInterne(a);
    }

    /* ─────────────── Garde des opérateurs ─────────────── */

    @Transactional(readOnly = true)
    public GardeDto garde(Utilisateur u) {
        Utilisateur moi = utilisateurs.findById(u.getId()).orElseThrow(ApiException::nonAuthentifie);
        return new GardeDto(moi.estEnGarde(), moi.getGardeDepuis(), utilisateurs.operateursEnGarde().size());
    }

    @Transactional
    public GardeDto changerGarde(Utilisateur u, Boolean enGarde) {
        if (u.getRole() != Role.URGENTISTE) throw ApiException.interdit();
        if (enGarde == null) throw ApiException.requeteInvalide("Indiquez si vous prenez ou quittez la garde.");
        Utilisateur moi = utilisateurs.findById(u.getId()).orElseThrow(ApiException::nonAuthentifie);
        if (moi.estEnGarde() != enGarde) {
            moi.setEnGarde(enGarde);
            audit.noter(moi, AuditService.GARDE, "compte", moi.getId(), enGarde ? "Prise de garde" : "Fin de garde");
        }
        int restants = utilisateurs.operateursEnGarde().size();
        for (Utilisateur s : equipe()) notifications.signaler(s, "garde", Map.of("operateursEnGarde", restants));
        return new GardeDto(moi.estEnGarde(), moi.getGardeDepuis(), restants);
    }

    /* ─────────────── Relais automatique ─────────────── */

    /** Alerte restée ouverte au-delà du délai : l'équipe médicale est alertée à son tour. */
    @Scheduled(fixedDelay = 10_000, initialDelay = 15_000)
    @Transactional
    public void relayer() {
        Instant limite = Instant.now().minus(delaiRelais);
        for (AlerteUrgence a : alertes.findByStatutAndRelayeeLeIsNullAndCreeLeBefore(StatutUrgence.OUVERTE, limite)) {
            a.relayer();
            messages.save(new MessageUrgence(a, null,
                    "Alerte transmise aussi à l'équipe médicale de garde : le premier disponible vous répond."));
            String contenu = a.getPatient().getNom() + " — " + a.getSituation() + " · sans prise en charge depuis "
                    + Math.max(1, Duration.between(a.getCreeLe(), Instant.now()).toMinutes()) + " min · Tél. " + a.getTelephone();
            for (Utilisateur s : renfort())
                notifications.notifier(s, NotificationService.URGENCE, "Urgence sans prise en charge", contenu,
                        "urgences.html?id=" + a.getId(), a.getId());
            diffuser(a);
        }
    }

    /* ─────────────── Appels liés à une alerte ─────────────── */

    /** Alerte sur laquelle l'utilisateur peut appeler (équipe) ou être appelé / rappeler (patient). */
    @Transactional(readOnly = true)
    public AlerteUrgence pourAppel(Utilisateur u, Long id) {
        AlerteUrgence a = accessible(u, id);
        if (a.getStatut() == StatutUrgence.CLOTUREE) throw ApiException.conflit("Cette alerte est clôturée.");
        return a;
    }

    /** Trace d'un appel dans le fil de l'alerte (appel manqué, durée…). */
    @Transactional
    public void journaliserAppel(AlerteUrgence a, String texte) {
        messages.save(new MessageUrgence(a, null, texte));
        a.toucher();
        alertes.save(a);
        diffuser(a);
    }

    public boolean estEquipe(Utilisateur u) {
        return u.estActif() && (u.getRole() == Role.ADMIN || u.getRole() == Role.MEDECIN || u.getRole() == Role.URGENTISTE);
    }

    /* ─────────────── interne ─────────────── */

    private void prendre(AlerteUrgence a, Utilisateur u) {
        a.prendreEnCharge(u);
        String qui = u.getRole() == Role.URGENTISTE ? "L'opérateur " + u.getNom() : u.getNom();
        messages.save(new MessageUrgence(a, null, qui + " a pris en charge votre alerte."));
        notifications.notifier(a.getPatient(), NotificationService.URGENCE, "Alerte prise en charge",
                u.getNom() + " suit votre situation. Gardez votre téléphone allumé.", "urgence.html?id=" + a.getId(), a.getId());
        for (Utilisateur s : equipe())
            if (!s.getId().equals(u.getId())) notifications.marquerReferenceLue(s, NotificationService.URGENCE, a.getId());
        audit.noter(u, AuditService.URGENCE_PRISE, "urgence", a.getId(), a.getSituation());
    }

    private void tracerConsultation(Utilisateur u, AlerteUrgence a) {
        String cle = u.getId() + ":" + a.getId();
        Instant derniere = consultationsTracees.get(cle);
        if (derniere != null && derniere.isAfter(Instant.now().minus(DELAI_AUDIT_CONSULTATION))) return;
        consultationsTracees.put(cle, Instant.now());
        if (consultationsTracees.size() > 20_000) consultationsTracees.clear();
        audit.noter(u, AuditService.URGENCE_CONSULTEE, "urgence", a.getId(), a.getPatient().getNom());
    }

    private void diffuser(AlerteUrgence a) {
        SignalUrgenceDto signal = new SignalUrgenceDto(a.getId(), a.getStatut().code());
        notifications.signaler(a.getPatient(), "urgence", signal);
        for (Utilisateur s : equipe()) notifications.signaler(s, "urgence", signal);
    }

    /** Qui reçoit les messages du patient : la personne qui suit l'alerte, sinon ceux qui l'ont reçue. */
    private List<Utilisateur> destinatairesPatient(AlerteUrgence a) {
        if (a.getPrisEnChargePar() != null) return List.of(a.getPrisEnChargePar());
        List<Utilisateur> l = new ArrayList<>(utilisateurs.operateursEnGarde());
        if (a.getRelayeeLe() != null || l.isEmpty()) l.addAll(renfort());
        return l;
    }

    /** Équipe médicale de renfort : médecins validés et administrateurs actifs. */
    private List<Utilisateur> renfort() {
        List<Utilisateur> l = new ArrayList<>(utilisateurs.medecinsActifs());
        l.addAll(utilisateurs.actifsDuRole(Role.ADMIN));
        return l;
    }

    /** Toute l'équipe d'urgence (opérateurs, médecins, admins), sans doublon. */
    private List<Utilisateur> equipe() {
        Map<Long, Utilisateur> l = new LinkedHashMap<>();
        for (Utilisateur u : utilisateurs.actifsDuRole(Role.URGENTISTE)) l.put(u.getId(), u);
        for (Utilisateur u : renfort()) l.put(u.getId(), u);
        return new ArrayList<>(l.values());
    }

    private AlerteUrgence accessible(Utilisateur u, Long id) {
        if (u.getRole() == Role.PATIENT)
            return alertes.findByIdAndPatientId(id, u.getId()).orElseThrow(() -> ApiException.introuvable("Alerte"));
        if (!estEquipe(u)) throw ApiException.interdit();
        return alertes.findById(id).orElseThrow(() -> ApiException.introuvable("Alerte"));
    }

    private DetailAlerteDto detailInterne(AlerteUrgence a) {
        return new DetailAlerteDto(AlerteDto.de(a),
                messages.findByAlerteIdOrderByCreeLeAscIdAsc(a.getId()).stream().map(MessageUrgenceDto::de).toList());
    }

    private static String titreEtape(String etape) {
        return switch (etape) {
            case "engagee" -> "Ambulance en route";
            case "sur_place" -> "Ambulance arrivée";
            case "transport" -> "Transport vers l'hôpital";
            case "arrivee" -> "Arrivée à destination";
            case "annulee" -> "Ambulance annulée";
            default -> "Ambulance";
        };
    }

    static String libelleEtape(String etape) {
        return switch (etape) {
            case "engagee" -> "ambulance engagée";
            case "sur_place" -> "sur place";
            case "transport" -> "transport en cours";
            case "arrivee" -> "arrivée";
            case "annulee" -> "annulée";
            default -> etape;
        };
    }

    private static String texte(String t, int max, String quoi) {
        if (t == null || t.isBlank()) return null;
        String v = t.trim();
        if (v.length() > max) throw ApiException.requeteInvalide(quoi + " fait au plus " + max + " caractères.");
        return v;
    }
}
