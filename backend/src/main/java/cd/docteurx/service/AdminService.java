package cd.docteurx.service;

import cd.docteurx.domain.DossierPatient;
import cd.docteurx.domain.Ordonnance;
import cd.docteurx.domain.Rappel;
import cd.docteurx.domain.StatutOrdonnance;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.CommandeRepository;
import cd.docteurx.repository.DossierPatientRepository;
import cd.docteurx.repository.OrdonnanceRepository;
import cd.docteurx.repository.RappelRepository;
import cd.docteurx.repository.RendezVousRepository;
import cd.docteurx.domain.RendezVous;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.AdminDtos.ActionDto;
import cd.docteurx.web.dto.AdminDtos.DossierDto;
import cd.docteurx.web.dto.AdminDtos.JourDto;
import cd.docteurx.web.dto.AdminDtos.RendezVousDto;
import cd.docteurx.web.dto.AdminDtos.RendezVousRequete;
import cd.docteurx.web.dto.AdminDtos.StatsDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Tableau de bord : indicateurs, dossiers, rendez-vous et actions groupées. */
@Service
public class AdminService {

    private static final ZoneId ZONE = ZoneId.of("Africa/Kinshasa");
    private static final String[] JOURS = {"Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim"};

    private final DossierPatientRepository dossiers;
    private final OrdonnanceRepository ordonnances;
    private final RendezVousRepository rendezVous;
    private final RappelRepository rappels;
    private final CommandeRepository commandes;
    private final NotificationService notifications;
    private final cd.docteurx.repository.UtilisateurRepository utilisateurs;
    private final cd.docteurx.repository.AlerteUrgenceRepository urgences;

    private static final java.time.format.DateTimeFormatter FORMAT_RDV =
            java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM 'à' HH'h'mm", java.util.Locale.FRENCH);

    public AdminService(DossierPatientRepository dossiers, OrdonnanceRepository ordonnances,
                        RendezVousRepository rendezVous, RappelRepository rappels, CommandeRepository commandes,
                        NotificationService notifications, cd.docteurx.repository.UtilisateurRepository utilisateurs,
                        cd.docteurx.repository.AlerteUrgenceRepository urgences) {
        this.utilisateurs = utilisateurs;
        this.urgences = urgences;
        this.dossiers = dossiers;
        this.ordonnances = ordonnances;
        this.rendezVous = rendezVous;
        this.rappels = rappels;
        this.commandes = commandes;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public StatsDto stats() {
        LocalDate aujourdhui = LocalDate.now(ZONE);
        LocalDate lundi = aujourdhui.with(DayOfWeek.MONDAY);
        long[] parJour = new long[7];
        for (Ordonnance o : ordonnances.findByCreeLeAfter(lundi.atStartOfDay(ZONE).toInstant())) {
            LocalDate jour = o.getCreeLe().atZone(ZONE).toLocalDate();
            parJour[jour.getDayOfWeek().getValue() - 1]++;
        }
        List<JourDto> semaine = new ArrayList<>();
        for (int i = 0; i < 7; i++)
            semaine.add(new JourDto(JOURS[i], parJour[i], lundi.plusDays(i).equals(aujourdhui)));

        long enAttente = ordonnances.countByStatut(StatutOrdonnance.EN_ATTENTE);
        return new StatsDto(
                dossiers.count(),
                rendezVous.countByDateHeureBetween(aujourdhui.atStartOfDay(), aujourdhui.atTime(LocalTime.MAX)),
                rappels.totalDestinatairesDepuis(aujourdhui.atStartOfDay(ZONE).toInstant()),
                enAttente,
                ordonnances.count() - enAttente,
                commandes.count(),
                semaine,
                utilisateurs.compterMedecinsEnAttente(),
                utilisateurs.medecinsActifs().size(),
                urgences.countByStatut(cd.docteurx.domain.StatutUrgence.OUVERTE));
    }

    @Transactional(readOnly = true)
    public List<DossierDto> dossiers(String recherche) {
        String q = recherche == null ? "" : recherche.trim().toLowerCase(Locale.ROOT);
        return dossiers.findAllByOrderByCodeAsc().stream()
                .filter(d -> q.isEmpty() || (d.getNom() + d.getCode() + d.getDiagnostic() + d.getStatut())
                        .toLowerCase(Locale.ROOT).contains(q))
                .map(DossierDto::de)
                .toList();
    }

    @Transactional
    public RendezVousDto programmer(Utilisateur admin, RendezVousRequete r) {
        if (r.dossierId() == null) throw ApiException.requeteInvalide("Choisissez un patient.");
        DossierPatient d = dossiers.findById(r.dossierId()).orElseThrow(() -> ApiException.introuvable("Dossier"));
        LocalDateTime quand;
        try {
            quand = LocalDate.parse(r.date()).atTime(LocalTime.parse(r.heure()));
        } catch (DateTimeParseException | NullPointerException e) {
            throw ApiException.requeteInvalide("Date ou heure invalide.");
        }
        if (quand.isBefore(LocalDateTime.now(ZONE).minusMinutes(1)))
            throw ApiException.requeteInvalide("La date du rendez-vous est déjà passée.");
        String type = r.type() == null || r.type().isBlank() ? "Téléconsultation" : r.type().trim();
        RendezVous rdv = rendezVous.save(new RendezVous(d, quand, type, admin));
        d.majSuivi(null, "RDV programmé", "violet");
        if (d.getUtilisateur() != null)
            notifications.notifier(d.getUtilisateur(), NotificationService.RENDEZ_VOUS, "Rendez-vous programmé",
                    type + " le " + quand.format(FORMAT_RDV) + ".", "home.html", rdv.getId());
        return RendezVousDto.de(rdv);
    }

    @Transactional(readOnly = true)
    public List<RendezVousDto> prochainsRendezVous() {
        return rendezVous.findByDateHeureGreaterThanEqualOrderByDateHeureAsc(LocalDate.now(ZONE).atStartOfDay())
                .stream().map(RendezVousDto::de).toList();
    }

    /** Envoi groupé de notifications internes avec conservation de la trace d'action. */
    @Transactional
    public ActionDto action(Utilisateur admin, String type) {
        int n;
        String message = switch (type) {
            case "medicaments" -> {
                n = notifications.notifierRole(cd.docteurx.domain.Role.PATIENT, NotificationService.RAPPEL, "Rappel de traitement",
                        "Pensez à suivre le traitement indiqué par votre professionnel de santé.", "home.html");
                yield "Rappels de médicaments envoyés à " + n + " patients.";
            }
            case "encouragement" -> {
                n = notifications.notifierRole(cd.docteurx.domain.Role.PATIENT, NotificationService.RAPPEL, "Un message pour vous",
                        "Votre santé compte. N'hésitez pas à reprendre contact avec votre équipe soignante.", "home.html");
                yield "Messages d'encouragement envoyés à " + n + " patients.";
            }
            case "rendez_vous" -> {
                LocalDate demain = LocalDate.now(ZONE).plusDays(1);
                List<RendezVous> rdvs = rendezVous.findByDateHeureBetweenOrderByDateHeureAsc(
                        demain.atStartOfDay(), demain.atTime(LocalTime.MAX));
                n = rdvs.size();
                for (RendezVous rdv : rdvs) {
                    if (rdv.getDossier().getUtilisateur() != null)
                        notifications.notifier(rdv.getDossier().getUtilisateur(), NotificationService.RENDEZ_VOUS,
                                "Rappel : rendez-vous demain",
                                rdv.getType() + " demain à " +
                                        rdv.getDateHeure().toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH'h'mm")) + ".",
                                "home.html", rdv.getId());
                }
                yield n == 0 ? "Aucun rendez-vous demain : aucun rappel à envoyer."
                             : n == 1 ? "Rappel programmé pour le rendez-vous de demain."
                           : "Rappels programmés pour les " + n + " rendez-vous de demain.";
            }
            default -> throw ApiException.requeteInvalide("Action inconnue : " + type);
        };
        if (n > 0) rappels.save(new Rappel(type, n, admin));
        return new ActionDto(type, n, message);
    }
}
