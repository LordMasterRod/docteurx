package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.service.DemandeConsultationService;
import cd.docteurx.web.dto.DemandeDtos.DemandeDto;
import cd.docteurx.web.dto.DemandeDtos.NouvelleDemandeRequete;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Demandes de consultation : le patient décrit son besoin, le premier médecin disponible qui accepte le prend. */
@RestController
@RequestMapping("/api/demandes")
public class DemandeController {

    private final DemandeConsultationService service;

    public DemandeController(DemandeConsultationService service) { this.service = service; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DemandeDto creer(HttpServletRequest req, @RequestBody NouvelleDemandeRequete body) {
        return service.creer(Acces.exiger(req, Role.PATIENT), body);
    }

    @GetMapping("/miennes")
    public List<DemandeDto> miennes(HttpServletRequest req) {
        return service.miennes(Acces.exiger(req, Role.PATIENT));
    }

    /** File d'attente du médecin connecté. */
    @GetMapping("/en-attente")
    public List<DemandeDto> enAttente(HttpServletRequest req) {
        return service.enAttentePour(Acces.exiger(req, Role.MEDECIN));
    }

    @GetMapping("/{id}")
    public DemandeDto une(HttpServletRequest req, @PathVariable Long id) {
        return service.une(Acces.exiger(req, Role.PATIENT, Role.MEDECIN), id);
    }

    @PostMapping("/{id}/acceptation")
    public DemandeDto accepter(HttpServletRequest req, @PathVariable Long id) {
        return service.accepter(Acces.exiger(req, Role.MEDECIN), id);
    }

    @PostMapping("/{id}/annulation")
    public DemandeDto annuler(HttpServletRequest req, @PathVariable Long id) {
        return service.annuler(Acces.exiger(req, Role.PATIENT), id);
    }
}
