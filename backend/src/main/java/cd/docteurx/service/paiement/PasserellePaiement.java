package cd.docteurx.service.paiement;

import cd.docteurx.domain.Paiement;

/**
 * Agrégateur Mobile Money (M-Pesa, Orange Money, Airtel Money, Afrimoney).
 * Déroulé type (ex. FlexPay) : la demande déclenche une invite sur le téléphone du client ;
 * l'agrégateur rappelle une URL de notification, mais le statut n'est tenu pour acquis
 * qu'après une vérification explicite auprès de l'agrégateur ({@link #verifier}).
 */
public interface PasserellePaiement {

    enum Etat { EN_ATTENTE, REUSSI, ECHOUE }

    record Initiation(boolean acceptee, String referenceFournisseur, String message) { }

    record Verification(Etat etat, String message) { }

    /** Identifiant de l'agrégateur (test, flexpay…). */
    String code();

    /** Envoie la demande de paiement au téléphone du client. */
    Initiation initier(Paiement paiement);

    /** Interroge l'agrégateur sur l'état réel du paiement. */
    Verification verifier(Paiement paiement);
}
