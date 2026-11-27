package cd.docteurx.web;

import cd.docteurx.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

/**
 * Attache l'utilisateur connecté à la requête, d'après l'en-tête « Authorization: Bearer &lt;jeton&gt; »
 * ou le cookie de session HttpOnly. Le contrôle des rôles est fait par {@link Acces}.
 * Protection CSRF : une requête POST/PUT/DELETE authentifiée par le seul cookie doit porter X-Requested-With.
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    static final String ATTRIBUT_JETON = "dx.jeton";
    private static final Set<String> SURES = Set.of("GET", "HEAD", "OPTIONS");

    private final AuthService auth;

    public AuthInterceptor(AuthService auth) { this.auth = auth; }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
        String entete = req.getHeader("Authorization");
        boolean parEntete = entete != null && entete.startsWith("Bearer ");
        String jeton = parEntete ? entete.substring(7).trim() : SessionCookie.lire(req);
        if (jeton == null) return true;
        if (!parEntete && !SURES.contains(req.getMethod()) && req.getHeader(SessionCookie.ENTETE_CSRF) == null)
            throw new ApiException(HttpStatus.FORBIDDEN, "Requête refusée (protection contre les requêtes intersites). Rechargez la page.");
        auth.utilisateurDuJeton(jeton).ifPresent(u -> {
            req.setAttribute(Acces.ATTRIBUT, u);
            req.setAttribute(ATTRIBUT_JETON, jeton);
        });
        return true;
    }

    /** Jeton de la session courante (pour fermer les autres appareils). */
    public static String jetonCourant(HttpServletRequest req) {
        Object j = req.getAttribute(ATTRIBUT_JETON);
        return j instanceof String s ? s : null;
    }
}
