package cd.docteurx.web;

import cd.docteurx.domain.Utilisateur;
import cd.docteurx.service.AuditService;
import cd.docteurx.service.AuthService;
import cd.docteurx.web.dto.AuthDtos.ConnexionRequete;
import cd.docteurx.web.dto.AuthDtos.InscriptionRequete;
import cd.docteurx.web.dto.AuthDtos.MotDePasseRequete;
import cd.docteurx.web.dto.AuthDtos.SessionDto;
import cd.docteurx.web.dto.AuthDtos.UtilisateurDto;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;

/**
 * Connexion et sessions. Le jeton est posé dans un cookie HttpOnly ; il reste aussi dans la réponse
 * pour les clients d'API (tests, frontend servi sur un autre domaine), qui l'envoient en en-tête Authorization.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) { this.auth = auth; }

    @PostMapping("/inscription")
    public ResponseEntity<SessionDto> inscription(HttpServletRequest req, HttpServletResponse res,
                                                  @RequestBody InscriptionRequete r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cookie(req, res, auth.inscrire(r)));
    }

    @PostMapping("/connexion")
    public SessionDto connexion(HttpServletRequest req, HttpServletResponse res, @RequestBody ConnexionRequete r) {
        return cookie(req, res, auth.connecter(r, AuditService.ip(req)));
    }

    /** Connexion directe aux comptes de démonstration (boutons Patient / Médecin / Urgentiste / Admin). */
    @PostMapping("/demo/{role}")
    public SessionDto demo(HttpServletRequest req, HttpServletResponse res, @PathVariable String role) {
        return cookie(req, res, auth.connecterDemo(role));
    }

    /** Reprend une session ouverte avant la v4.3.4 (jeton en en-tête) et pose le cookie HttpOnly. */
    @PostMapping("/cookie")
    public ResponseEntity<Void> poserCookie(HttpServletRequest req, HttpServletResponse res) {
        String entete = req.getHeader("Authorization");
        String jeton = entete != null && entete.startsWith("Bearer ") ? entete.substring(7).trim() : null;
        var s = auth.session(jeton).orElseThrow(ApiException::nonAuthentifie);
        SessionCookie.poser(req, res, s.getJeton(), Duration.between(Instant.now(), s.getExpireLe()));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/moi")
    public UtilisateurDto moi(HttpServletRequest req) {
        Utilisateur u = Acces.exigerCompte(req);
        return UtilisateurDto.de(u);
    }

    @PostMapping("/mot-de-passe")
    public UtilisateurDto motDePasse(HttpServletRequest req, @RequestBody MotDePasseRequete r) {
        Utilisateur u = Acces.exigerCompte(req);
        return auth.changerMotDePasse(u, AuthInterceptor.jetonCourant(req), r.actuel(), r.nouveau());
    }

    @PostMapping("/deconnexion")
    public ResponseEntity<Void> deconnexion(HttpServletRequest req, HttpServletResponse res) {
        auth.deconnecter(SessionCookie.jeton(req));
        SessionCookie.effacer(req, res);
        return ResponseEntity.noContent().build();
    }

    private SessionDto cookie(HttpServletRequest req, HttpServletResponse res, SessionDto s) {
        SessionCookie.poser(req, res, s.jeton(), auth.dureeSession());
        return s;
    }
}
