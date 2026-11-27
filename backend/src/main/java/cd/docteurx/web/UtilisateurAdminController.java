package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.service.AuditService;
import cd.docteurx.service.UtilisateurAdminService;
import cd.docteurx.web.dto.AuditDtos.EntreeAuditDto;
import cd.docteurx.web.dto.UtilisateurAdminDtos.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;

/** Comptes et journal d'audit, réservés aux administrateurs. */
@RestController
@RequestMapping("/api/admin")
public class UtilisateurAdminController {

    private final UtilisateurAdminService service;
    private final AuditService audit;

    public UtilisateurAdminController(UtilisateurAdminService service, AuditService audit) {
        this.service = service;
        this.audit = audit;
    }

    @GetMapping("/utilisateurs")
    public ListeUtilisateursDto lister(HttpServletRequest req, @RequestParam(required = false) String q,
                                       @RequestParam(required = false) String role,
                                       @RequestParam(required = false) String statut) {
        Acces.exiger(req, Role.ADMIN);
        return service.lister(q, role, statut);
    }

    @PostMapping("/utilisateurs")
    @ResponseStatus(HttpStatus.CREATED)
    public CompteCreeDto creer(HttpServletRequest req, @RequestBody NouveauCompteRequete r) {
        return service.creer(Acces.exiger(req, Role.ADMIN), r);
    }

    @PostMapping("/utilisateurs/{id}/suspension")
    public UtilisateurAdminDto suspendre(HttpServletRequest req, @PathVariable Long id, @RequestBody MotifRequete r) {
        return service.suspendre(Acces.exiger(req, Role.ADMIN), id, r);
    }

    @PostMapping("/utilisateurs/{id}/reactivation")
    public UtilisateurAdminDto reactiver(HttpServletRequest req, @PathVariable Long id) {
        return service.reactiver(Acces.exiger(req, Role.ADMIN), id);
    }

    @PostMapping("/utilisateurs/{id}/reinitialisation")
    public CompteCreeDto reinitialiser(HttpServletRequest req, @PathVariable Long id) {
        return service.reinitialiser(Acces.exiger(req, Role.ADMIN), id);
    }

    /** Journal d'audit, du plus récent au plus ancien ; ?avant=id pour la page suivante. */
    @GetMapping("/journal")
    public List<EntreeAuditDto> journal(HttpServletRequest req,
                                        @RequestParam(required = false) Long avant,
                                        @RequestParam(required = false) String action,
                                        @RequestParam(required = false) String cibleType,
                                        @RequestParam(required = false) Long cibleId,
                                        @RequestParam(required = false) String depuis,
                                        @RequestParam(required = false) String q,
                                        @RequestParam(defaultValue = "100") int limite) {
        Acces.exiger(req, Role.ADMIN);
        return audit.rechercher(avant, action, cibleType, cibleId, date(depuis), q, limite);
    }

    @GetMapping("/journal.csv")
    public ResponseEntity<byte[]> exporter(HttpServletRequest req,
                                           @RequestParam(required = false) String action,
                                           @RequestParam(required = false) String depuis,
                                           @RequestParam(required = false) String q) {
        Utilisateur admin = Acces.exiger(req, Role.ADMIN);
        String csv = audit.exporterCsv(admin, action, date(depuis), q);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"journal-audit-" + LocalDate.now() + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    private static Instant date(String jour) {
        if (jour == null || jour.isBlank()) return null;
        try { return LocalDate.parse(jour).atStartOfDay(ZoneId.of("Africa/Kinshasa")).toInstant(); }
        catch (DateTimeParseException e) { throw ApiException.requeteInvalide("Date invalide (AAAA-MM-JJ)."); }
    }
}
