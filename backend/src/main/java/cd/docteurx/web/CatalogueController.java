package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.service.CatalogueService;
import cd.docteurx.web.dto.CatalogueDtos.MedecinDto;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class CatalogueController {

    private final CatalogueService service;

    public CatalogueController(CatalogueService service) { this.service = service; }

    @GetMapping("/medecins")
    public List<MedecinDto> medecins(HttpServletRequest req, @RequestParam(required = false) String disponibilite,
                                     @RequestParam(required = false) String specialite) {
        Acces.exigerCompte(req);
        return service.medecins(disponibilite, specialite);
    }

    @GetMapping("/medecins/{id}")
    public MedecinDto medecin(HttpServletRequest req, @PathVariable Long id) {
        Acces.exigerCompte(req);
        return service.medecin(id);
    }
}
