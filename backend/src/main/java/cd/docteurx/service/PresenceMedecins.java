package cd.docteurx.service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cd.docteurx.domain.Appel;
import cd.docteurx.domain.Medecin;
import cd.docteurx.domain.StatutUrgence;
import cd.docteurx.repository.AlerteUrgenceRepository;
import cd.docteurx.repository.AppelRepository;
import cd.docteurx.repository.MedecinRepository;
import cd.docteurx.temps.DiffuseurTempsReel;

/**
 * Disponibilité réelle des médecins, vue par les patients :
 * en consultation (appel en cours), sur une urgence, disponible (et connecté), bientôt disponible, hors ligne, absent.
 * Toute variation est diffusée en temps réel (événement « presence ») : les listes se mettent à jour seules.
 */
@Service
public class PresenceMedecins {

    /** statut : disponible, consultation, urgence, bientot, hors_ligne, absent. */
    public record Etat(String statut, String libelle) {
        /** Équivalent dans l'ancien champ « disponibilite » (now, soon, off) utilisé par les listes et les filtres. */
        public String disponibilite() {
            return switch (statut) {
                case "disponible" -> "now";
                case "consultation", "urgence", "bientot" -> "soon";
                default -> "off";
            };
        }
    }

    /** Coupure tolérée avant d'afficher « hors ligne » (rechargement de page, réseau mobile). */
    private static final Duration TOLERANCE = Duration.ofSeconds(90);

    private final MedecinRepository medecins;
    private final AppelRepository appels;
    private final AlerteUrgenceRepository alertes;
    private final DiffuseurTempsReel diffuseur;
    private final Map<Long, Etat> derniers = new ConcurrentHashMap<>();

    public PresenceMedecins(MedecinRepository medecins, AppelRepository appels, AlerteUrgenceRepository alertes,
                            DiffuseurTempsReel diffuseur) {
        this.medecins = medecins;
        this.appels = appels;
        this.alertes = alertes;
        this.diffuseur = diffuseur;
    }

    public Etat etat(Medecin m) {
        if (m.getUtilisateur() == null) return new Etat("absent", "Indisponible");
        Long u = m.getUtilisateur().getId();
        if (!appels.actifsDe(u, List.of(Appel.Statut.EN_COURS)).isEmpty()) return new Etat("consultation", "En consultation");
        if (alertes.countByPrisEnChargeParIdAndStatut(u, StatutUrgence.PRISE_EN_CHARGE) > 0) return new Etat("urgence", "Sur une urgence");
        String attente = m.getAttente() == null || m.getAttente().isBlank() ? null : m.getAttente();
        return switch (m.getDisponibilite()) {
            case "now" -> diffuseur.present(u, TOLERANCE) ? new Etat("disponible", "Disponible") : new Etat("hors_ligne", "Hors ligne");
            case "soon" -> new Etat("bientot", attente == null ? "Bientôt disponible" : attente);
            default -> new Etat("absent", attente == null ? "Indisponible" : attente);
        };
    }

    /** Toutes les 5 s : diffuse les changements de statut à tous les connectés. */
    @Scheduled(fixedDelay = 5_000, initialDelay = 10_000)
    @Transactional(readOnly = true)
    public void verifier() {
        for (Medecin m : medecins.findAll()) {
            if (m.getUtilisateur() == null || !m.getUtilisateur().estActif()) continue;
            Etat e = etat(m);
            Etat avant = derniers.put(m.getId(), e);
            if (avant != null && !avant.equals(e))
                diffuseur.diffuserATous("presence", Map.of("medecinId", m.getId(), "statut", e.statut(),
                        "libelle", e.libelle(), "disponibilite", e.disponibilite()));
        }
    }
}
