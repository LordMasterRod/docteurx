package cd.docteurx.web;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

import java.time.Duration;

/**
 * Cookie de session « dx_session » : HttpOnly (illisible par le JavaScript de la page, donc par un script injecté),
 * SameSite=Lax et Secure en HTTPS. Les requêtes qui modifient des données et s'authentifient par ce cookie
 * doivent porter l'en-tête X-Requested-With (protection CSRF : un autre site ne peut pas l'ajouter).
 */
public final class SessionCookie {

    public static final String NOM = "dx_session";
    public static final String ENTETE_CSRF = "X-Requested-With";

    private SessionCookie() { }

    public static void poser(HttpServletRequest req, HttpServletResponse res, String jeton, Duration duree) {
        res.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(NOM, jeton)
                .httpOnly(true).secure(https(req)).sameSite("Lax").path("/").maxAge(duree).build().toString());
    }

    public static void effacer(HttpServletRequest req, HttpServletResponse res) {
        res.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(NOM, "")
                .httpOnly(true).secure(https(req)).sameSite("Lax").path("/").maxAge(0).build().toString());
    }

    public static String lire(HttpServletRequest req) {
        if (req.getCookies() == null) return null;
        for (Cookie c : req.getCookies()) if (NOM.equals(c.getName()) && !c.getValue().isBlank()) return c.getValue();
        return null;
    }

    /** Jeton de la requête : en-tête Authorization (API, tests) ou cookie (navigateur). */
    public static String jeton(HttpServletRequest req) {
        String entete = req.getHeader("Authorization");
        if (entete != null && entete.startsWith("Bearer ")) return entete.substring(7).trim();
        return lire(req);
    }

    private static boolean https(HttpServletRequest req) {
        return req.isSecure() || "https".equalsIgnoreCase(req.getHeader("X-Forwarded-Proto"));
    }
}
