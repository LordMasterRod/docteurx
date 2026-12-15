package cd.docteurx.web.dto;

import cd.docteurx.web.dto.OrdonnanceDtos.OrdonnanceDto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Dossier complet du patient, ouvert par le médecin qui a pris la consultation. */
public final class DossierDtos {
    private DossierDtos() { }

    public record DossierCompletDto(PatientDto patient, DemandeCouranteDto demande, List<OrdonnanceDto> ordonnances,
                                    List<FichierDossierDto> fichiers, List<ConsultationDto> consultations,
                                    List<UrgenceResumeDto> urgences) { }

    public record PatientDto(Long id, String nom, String age, String sexe, LocalDate dateNaissance,
                             String telephone, String email, Instant membreDepuis) { }

    public record DemandeCouranteDto(Long id, String specialite, String motif, Long ordonnanceId, Instant creeLe, Instant priseLe) { }

    /** courante : pièce jointe de cette conversation (sinon d'une consultation précédente). */
    public record FichierDossierDto(Long messageId, Long conversationId, String nom, String type, Integer taille,
                                    Instant creeLe, String envoyePar, String medecin, boolean courante) { }

    public record ConsultationDto(Long conversationId, String medecin, String specialite, Instant debut,
                                  Instant derniereActivite, long messages, boolean courante) { }

    public record UrgenceResumeDto(Long id, String situation, String statut, Instant creeLe, String noteCloture) { }
}
