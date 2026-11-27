package cd.docteurx.web.dto;

import cd.docteurx.domain.Ordonnance;
import java.time.Instant;
import java.util.List;

/** Objets échangés par /api/ordonnances. */
public final class OrdonnanceDtos {
    private OrdonnanceDtos() { }

    /** dateNaissance (AAAA-MM-JJ) et sexe (F/M) : à fournir si le profil du patient ne les contient pas encore. */
    public record NouvelleOrdonnanceRequete(String specialite, String motif, String fievre,
                                            String observations, String orientation,
                                            List<String> medicaments, String dateNaissance, String sexe) { }

    public record AjustementRequete(List<String> medicaments, String note) { }

    /** photos : identifiants des photos jointes (à télécharger via /api/ordonnances/{id}/photos/{photo}). */
    public record OrdonnanceDto(Long id, String patient, String specialite, String motif,
                                String fievre, String observations, String orientation,
                                List<String> medicaments, String statut, String note,
                                String medecin, String medecinNumeroOrdre, Instant creeLe, Instant traiteeLe,
                                List<Long> photos, String codeVerification, Instant delivreeLe, String delivreePar,
                                String patientAge, String patientSexe, java.time.LocalDate patientNaissance) {
        public static OrdonnanceDto de(Ordonnance o) { return de(o, List.of()); }

        public static OrdonnanceDto de(Ordonnance o, List<Long> photos) {
            return new OrdonnanceDto(o.getId(), o.getPatientNom(), o.getSpecialite(), o.getMotif(),
                    o.getFievre(), o.getObservations(), o.getOrientation(),
                    List.copyOf(o.getMedicaments()), o.getStatut().code(), o.getNoteMedecin(),
                    o.getMedecin() == null ? null : o.getMedecin().getNom(),
                    o.getMedecin() == null ? null : o.getMedecin().getNumeroOrdre(),
                    o.getCreeLe(), o.getTraiteeLe(), photos == null ? List.of() : photos,
                    o.getCodeVerification(), o.getDelivreeLe(),
                    o.getDelivreePar() == null ? null : o.getDelivreePar().getNom(),
                    o.getPatientAge(), o.getPatientSexe(), o.getPatientNaissance());
        }
    }

    /** Photo encodée en base64 (JPEG, PNG ou WebP, 3 Mo au plus une fois décodée). */
    public record PhotoRequete(String typeMime, String donnees) { }

    public record PhotoDto(Long id) { }
}
