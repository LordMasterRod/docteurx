package cd.docteurx.web;

import cd.docteurx.domain.Specialites;
import cd.docteurx.service.AuthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Informations publiques : santé du serveur, options d'affichage, spécialités. */
@RestController
public class InfoController {

    private final AuthService auth;
    private final cd.docteurx.service.UrgenceService urgences;

    public InfoController(AuthService auth, cd.docteurx.service.UrgenceService urgences) {
        this.auth = auth;
        this.urgences = urgences;
    }

    @GetMapping("/api/info")
    public Map<String, Object> info() {
        return Map.of("application", "Docteur X", "version", "4.4.2", "base", "PostgreSQL", "mode", "serveur",
                "connexionDemo", auth.connexionDemoActive(), "relaisUrgenceSecondes", urgences.delaiRelaisSecondes(),
                "versionCgu", AuthService.VERSION_CGU, "versionConsentement", AuthService.VERSION_CONSENTEMENT);
    }

    @GetMapping("/api/specialites")
    public List<String> specialites() { return Specialites.LISTE; }
}
