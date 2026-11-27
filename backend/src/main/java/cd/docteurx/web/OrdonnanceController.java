package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.service.OrdonnanceService;
import cd.docteurx.domain.PieceJointe;
import cd.docteurx.web.dto.OrdonnanceDtos.AjustementRequete;
import cd.docteurx.web.dto.OrdonnanceDtos.PhotoDto;
import cd.docteurx.web.dto.OrdonnanceDtos.PhotoRequete;
import cd.docteurx.web.dto.OrdonnanceDtos.NouvelleOrdonnanceRequete;
import cd.docteurx.web.dto.OrdonnanceDtos.OrdonnanceDto;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ordonnances")
public class OrdonnanceController {

    private final OrdonnanceService service;

    private final cd.docteurx.service.AuditService audit;

    public OrdonnanceController(OrdonnanceService service, cd.docteurx.service.AuditService audit) {
        this.service = service;
        this.audit = audit;
    }

    /** Forum médecins : toutes les ordonnances (filtre ?statut=en_attente|validee|modifiee&q=texte). */
    @GetMapping
    public List<OrdonnanceDto> lister(HttpServletRequest req,
                                      @RequestParam(required = false) String statut,
                                      @RequestParam(required = false) String q) {
        var u = Acces.exiger(req, Role.MEDECIN, Role.ADMIN);
        var liste = service.lister(statut, q);
        audit.noterUneFois(u, cd.docteurx.service.AuditService.DOSSIER_CONSULTE, "forum", null,
                liste.size() + " dossier(s) affiché(s)" + (q == null || q.isBlank() ? "" : " · recherche « " + q.trim() + " »"),
                java.time.Duration.ofMinutes(10));
        return liste;
    }

    /** Badge du menu : nombre d'ordonnances à relire. */
    @GetMapping("/en-attente/total")
    public Map<String, Long> totalEnAttente(HttpServletRequest req) {
        Acces.exiger(req, Role.MEDECIN, Role.ADMIN);
        return Map.of("total", service.enAttente());
    }

    /** Historique du patient connecté. */
    @GetMapping("/miennes")
    public List<OrdonnanceDto> miennes(HttpServletRequest req) {
        return service.duPatient(Acces.exiger(req, Role.PATIENT));
    }

    /** Envoi d'un pré-diagnostic par le patient. */
    @PostMapping
    public ResponseEntity<OrdonnanceDto> creer(HttpServletRequest req, @RequestBody NouvelleOrdonnanceRequete r) {
        Utilisateur patient = Acces.exiger(req, Role.PATIENT);
        return ResponseEntity.status(HttpStatus.CREATED).body(service.creer(patient, r));
    }

    @PostMapping("/{id}/validation")
    public OrdonnanceDto valider(HttpServletRequest req, @PathVariable Long id) {
        return service.valider(id, Acces.exiger(req, Role.MEDECIN, Role.ADMIN));
    }

    /** Photo jointe par le patient à sa demande (base64, 3 au plus). */
    @PostMapping("/{id}/photos")
    public ResponseEntity<PhotoDto> ajouterPhoto(HttpServletRequest req, @PathVariable Long id,
                                                 @RequestBody PhotoRequete r) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.ajouterPhoto(Acces.exiger(req, Role.PATIENT), id, r));
    }

    @GetMapping("/{id}/photos/{photo}")
    public ResponseEntity<byte[]> photo(HttpServletRequest req, @PathVariable Long id, @PathVariable Long photo) {
        PieceJointe p = service.photo(Acces.exiger(req), id, photo);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(p.getTypeMime()))
                .header("Cache-Control", "private, max-age=3600")
                .header("X-Content-Type-Options", "nosniff")
                .body(p.getDonnees());
    }

    @PutMapping("/{id}/ajustement")
    public OrdonnanceDto ajuster(HttpServletRequest req, @PathVariable Long id, @RequestBody AjustementRequete r) {
        return service.ajuster(id, Acces.exiger(req, Role.MEDECIN, Role.ADMIN), r);
    }
}
