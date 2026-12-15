package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.email.EmailService;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;

/** Contrôle des e-mails par l'administrateur : configuration, derniers envois, e-mail de test. */
@RestController
@RequestMapping("/api/admin/emails")
public class EmailAdminController {

    private final EmailService email;

    public EmailAdminController(EmailService email) { this.email = email; }

    @GetMapping
    public Map<String, Object> etat(HttpServletRequest req) {
        Acces.exiger(req, Role.ADMIN);
        List<EmailService.EmailJournal> l = email.derniers();
        return Map.of("fournisseur", email.fournisseur(), "urlPublique", email.urlPublique(), "derniers", l);
    }

    public record TestRequete(String a) { }

    /** Envoie un e-mail de test à l'adresse indiquée (ou à celle de l'administrateur). */
    @PostMapping("/test")
    public Map<String, Object> test(HttpServletRequest req, @RequestBody(required = false) TestRequete r) {
        Utilisateur admin = Acces.exiger(req, Role.ADMIN);
        String a = r == null || r.a() == null || r.a().isBlank() ? admin.getEmail() : r.a().trim();
        if (!a.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) throw ApiException.requeteInvalide("Adresse e-mail invalide.");
        boolean ok = email.envoyer(a, null, "Test d'envoi · Docteur X",
                "<p style=\"font-family:Arial,sans-serif\">Les e-mails de Docteur X fonctionnent : vous recevrez les notifications ici quand vous n'êtes pas connecté.</p>",
                "Les e-mails de Docteur X fonctionnent : vous recevrez les notifications ici quand vous n'êtes pas connecté.");
        return Map.of("envoye", ok, "fournisseur", email.fournisseur(), "a", a);
    }
}
