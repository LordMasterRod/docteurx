package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.StatutCompte;
import cd.docteurx.domain.Utilisateur;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;

import java.util.Arrays;

/**
 * Contrôle d'accès.
 * <ul>
 *   <li>{@link #exiger} : connecté, rôle autorisé ET compte actif (un médecin non validé est refusé) ;</li>
 *   <li>{@link #exigerCompte} : connecté et rôle autorisé, quel que soit le statut du compte
 *       (profil, notifications, suivi de sa propre demande).</li>
 * </ul>
 */
public final class Acces {

    static final String ATTRIBUT = "dx.utilisateur";

    private Acces() { }

    public static Utilisateur exiger(HttpServletRequest req, Role... roles) {
        Utilisateur u = exigerCompte(req, roles);
        if (!u.estActif()) throw compteInactif(u);
        return u;
    }

    public static Utilisateur exigerCompte(HttpServletRequest req, Role... roles) {
        Object u = req.getAttribute(ATTRIBUT);
        if (!(u instanceof Utilisateur utilisateur)) throw ApiException.nonAuthentifie();
        if (roles.length > 0 && Arrays.stream(roles).noneMatch(r -> r == utilisateur.getRole()))
            throw ApiException.interdit();
        return utilisateur;
    }

    static ApiException compteInactif(Utilisateur u) {
        String message = switch (u.getStatut()) {
            case EN_ATTENTE -> "Votre compte est en attente de vérification de votre numéro d'Ordre par l'autorité de contrôle.";
            case REFUSE -> "Votre demande de compte a été refusée" +
                    (u.getMotifDecision() == null ? "." : " : " + u.getMotifDecision());
            case SUSPENDU -> "Votre compte est suspendu" +
                    (u.getMotifDecision() == null ? "." : " : " + u.getMotifDecision());
            case ACTIF -> "";
        };
        return new ApiException(HttpStatus.FORBIDDEN, message);
    }

    /** Vrai si le statut empêche d'exercer (utile aux services). */
    public static boolean bloque(Utilisateur u) { return u.getStatut() != StatutCompte.ACTIF; }
}
