package cd.docteurx.service.paiement;

import cd.docteurx.domain.Paiement;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agrégateur de test : aucun argent ne circule. Le patient voit un écran « mode test »
 * qui simule la validation (ou le refus) sur son téléphone. À remplacer par un agrégateur réel
 * (PAIEMENT_FOURNISSEUR) avant l'ouverture au public.
 */
public class PasserelleTest implements PasserellePaiement {

    private final Map<String, Verification> decisions = new ConcurrentHashMap<>();

    @Override public String code() { return "test"; }

    @Override
    public Initiation initier(Paiement paiement) {
        String ref = "TEST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        decisions.put(ref, new Verification(Etat.EN_ATTENTE, null));
        return new Initiation(true, ref, "Demande envoyée (mode test).");
    }

    @Override
    public Verification verifier(Paiement paiement) {
        return decisions.getOrDefault(paiement.getReferenceFournisseur(), new Verification(Etat.EN_ATTENTE, null));
    }

    /** Simule la réponse du client sur son téléphone. */
    public void simuler(String referenceFournisseur, boolean accepte) {
        decisions.put(referenceFournisseur, accepte
                ? new Verification(Etat.REUSSI, "Paiement confirmé (mode test).")
                : new Verification(Etat.ECHOUE, "Paiement refusé sur le téléphone (mode test)."));
    }
}
