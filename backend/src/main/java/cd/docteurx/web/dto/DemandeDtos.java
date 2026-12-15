package cd.docteurx.web.dto;

import java.time.Instant;

public final class DemandeDtos {
    private DemandeDtos() { }

    /** specialite vide = n'importe quel médecin ; ordonnanceId = pré-diagnostic à joindre ; identité si absente du compte. */
    public record NouvelleDemandeRequete(String specialite, String motif, Long ordonnanceId,
                                         String dateNaissance, String sexe) { }

    /**
     * Vue patient : médecin et conversation une fois acceptée, nombre de médecins prévenus.
     * Vue médecin : âge et sexe avant d'accepter, nom du patient seulement après.
     */
    public record DemandeDto(Long id, String statut, String specialite, String motif, Long ordonnanceId,
                             Instant creeLe, Instant priseLe, String medecin, Long conversationId,
                             Integer medecinsPrevenus, Boolean medecinsEnLigne,
                             String patient, String patientAge, String patientSexe) { }

    /** Événement temps réel « demande » : nouvelle, prise, acceptee, annulee, expiree. */
    public record SignalDemandeDto(Long demandeId, String evenement, Long conversationId) { }
}
