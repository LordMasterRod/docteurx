package cd.docteurx.web.dto;

import cd.docteurx.domain.DossierPatient;
import cd.docteurx.domain.RendezVous;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/** Objets échangés par /api/admin. */
public final class AdminDtos {
    private AdminDtos() { }

    public record StatsDto(long patients, long rendezVousAujourdhui, long rappelsAujourdhui,
                           long ordonnancesEnAttente, long ordonnancesTraitees, long commandes,
                           List<JourDto> semaine, long comptesAVerifier, long medecinsActifs,
                           long urgencesOuvertes) { }

    /** Nombre de consultations (pré-diagnostics) pour un jour de la semaine en cours. */
    public record JourDto(String jour, long consultations, boolean aujourdhui) { }

    public record DossierDto(Long id, String code, String nom, Integer age, String diagnostic,
                             String statut, String ton, Instant derniereActivite) {
        public static DossierDto de(DossierPatient d) {
            return new DossierDto(d.getId(), d.getCode(), d.getNom(), d.getAge(), d.getDiagnostic(),
                    d.getStatut(), d.getTon(), d.getDerniereActivite());
        }
    }

    /** date au format AAAA-MM-JJ, heure au format HH:MM. */
    public record RendezVousRequete(Long dossierId, String date, String heure, String type) { }

    public record RendezVousDto(Long id, String patient, String code, LocalDateTime dateHeure, String type) {
        public static RendezVousDto de(RendezVous r) {
            return new RendezVousDto(r.getId(), r.getDossier().getNom(), r.getDossier().getCode(),
                    r.getDateHeure(), r.getType());
        }
    }

    public record ActionDto(String type, int destinataires, String message) { }
}
