package cd.docteurx.temps;

/**
 * Événement à pousser vers les navigateurs d'un utilisateur, publié pendant une transaction
 * et envoyé seulement après sa validation (voir {@link DiffuseurTempsReel}).
 */
public record EvenementTempsReel(Long utilisateurId, String nom, Object donnees) { }
