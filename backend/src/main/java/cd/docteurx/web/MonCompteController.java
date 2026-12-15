package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.UtilisateurRepository;
import cd.docteurx.service.AuditService;
import cd.docteurx.service.AuthService;
import cd.docteurx.web.dto.AuthDtos.UtilisateurDto;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/**
 * « Mon compte » pour tous les rôles : coordonnées, consentement au traitement des données de santé (patients).
 * Le changement de mot de passe est dans {@link AuthController}.
 */
@RestController
@RequestMapping("/api/compte")
public class MonCompteController {

    public record CoordonneesRequete(String nom, String telephone, String dateNaissance, String sexe) { }

    private final UtilisateurRepository utilisateurs;
    private final AuditService audit;

    public MonCompteController(UtilisateurRepository utilisateurs, AuditService audit) {
        this.utilisateurs = utilisateurs;
        this.audit = audit;
    }

    @PutMapping
    @Transactional
    public UtilisateurDto coordonnees(HttpServletRequest req, @RequestBody CoordonneesRequete r) {
        Utilisateur u = moi(req);
        if (r.nom() != null) {
            String nom = r.nom().trim().replaceAll("\\s+", " ");
            if (nom.length() < 2 || nom.length() > 120) throw ApiException.requeteInvalide("Indiquez votre nom complet.");
            u.setNom(nom);
        }
        if (r.telephone() != null) {
            String t = AuthService.telephoneOptionnel(r.telephone());
            if (t == null && (u.getRole() == Role.MEDECIN || u.getRole() == Role.URGENTISTE))
                throw ApiException.requeteInvalide("Un numéro de téléphone joignable est obligatoire pour votre rôle.");
            u.setTelephone(t);
        }
        if (u.getRole() == Role.PATIENT && (r.dateNaissance() != null || r.sexe() != null))
            u.setIdentite(AuthService.dateNaissance(r.dateNaissance(), false), AuthService.sexe(r.sexe(), false));
        return UtilisateurDto.de(u);
    }

    public record PreferencesRequete(Boolean notificationsEmail) { }

    /** Préférences : copie des notifications par e-mail quand on n'est pas connecté. */
    @PutMapping("/preferences")
    @Transactional
    public UtilisateurDto preferences(HttpServletRequest req, @RequestBody PreferencesRequete r) {
        Utilisateur u = moi(req);
        if (r.notificationsEmail() != null) {
            u.setNotificationsEmail(r.notificationsEmail());
            audit.noter(u, "preferences", "compte", u.getId(),
                    "Notifications par e-mail " + (r.notificationsEmail() ? "activées" : "désactivées"));
        }
        return UtilisateurDto.de(u);
    }

    /** Consentement explicite, daté et versionné, au traitement des données de santé saisies dans le pré-diagnostic. */
    @PostMapping("/consentement")
    @Transactional
    public UtilisateurDto consentir(HttpServletRequest req) {
        Utilisateur u = moi(req);
        if (u.getRole() != Role.PATIENT) throw ApiException.interdit();
        u.consentirSante(AuthService.VERSION_CONSENTEMENT);
        audit.noter(u, AuditService.CONSENTEMENT, "compte", u.getId(), "Consentement donné (version " + AuthService.VERSION_CONSENTEMENT + ")");
        return UtilisateurDto.de(u);
    }

    /** Retrait du consentement : plus de nouveau pré-diagnostic tant qu'il n'est pas redonné. */
    @DeleteMapping("/consentement")
    @Transactional
    public UtilisateurDto retirer(HttpServletRequest req) {
        Utilisateur u = moi(req);
        if (u.getRole() != Role.PATIENT) throw ApiException.interdit();
        u.retirerConsentementSante();
        audit.noter(u, AuditService.CONSENTEMENT, "compte", u.getId(), "Consentement retiré");
        return UtilisateurDto.de(u);
    }

    private Utilisateur moi(HttpServletRequest req) {
        Utilisateur session = Acces.exigerCompte(req);
        return utilisateurs.findById(session.getId()).orElseThrow(ApiException::nonAuthentifie);
    }
}
