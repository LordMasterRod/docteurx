package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.service.AdminService;
import cd.docteurx.web.dto.AdminDtos.ActionDto;
import cd.docteurx.web.dto.AdminDtos.DossierDto;
import cd.docteurx.web.dto.AdminDtos.RendezVousDto;
import cd.docteurx.web.dto.AdminDtos.RendezVousRequete;
import cd.docteurx.web.dto.AdminDtos.StatsDto;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService service;

    private final cd.docteurx.service.AuditService audit;

    public AdminController(AdminService service, cd.docteurx.service.AuditService audit) {
        this.service = service;
        this.audit = audit;
    }

    @GetMapping("/stats")
    public StatsDto stats(HttpServletRequest req) {
        Acces.exiger(req, Role.ADMIN);
        return service.stats();
    }

    @GetMapping("/dossiers")
    public List<DossierDto> dossiers(HttpServletRequest req, @RequestParam(required = false) String q) {
        var admin = Acces.exiger(req, Role.ADMIN);
        var liste = service.dossiers(q);
        audit.noterUneFois(admin, cd.docteurx.service.AuditService.DOSSIER_CONSULTE, "dossiers", null,
                liste.size() + " dossier(s) affiché(s)" + (q == null || q.isBlank() ? "" : " · recherche « " + q.trim() + " »"),
                java.time.Duration.ofMinutes(10));
        return liste;
    }

    @GetMapping("/rendez-vous")
    public List<RendezVousDto> rendezVous(HttpServletRequest req) {
        Acces.exiger(req, Role.ADMIN);
        return service.prochainsRendezVous();
    }

    @PostMapping("/rendez-vous")
    public ResponseEntity<RendezVousDto> programmer(HttpServletRequest req, @RequestBody RendezVousRequete r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.programmer(Acces.exiger(req, Role.ADMIN), r));
    }

    /** Actions groupées : medicaments, encouragement, rendez_vous. */
    @PostMapping("/actions/{type}")
    public ActionDto action(HttpServletRequest req, @PathVariable String type) {
        return service.action(Acces.exiger(req, Role.ADMIN), type);
    }
}
