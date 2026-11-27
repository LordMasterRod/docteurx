package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.service.UrgenceService;
import cd.docteurx.web.dto.UrgenceDtos.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/urgences")
public class UrgenceController {

    private static final Role[] EQUIPE = {Role.URGENTISTE, Role.MEDECIN, Role.ADMIN};
    private static final Role[] TOUS = {Role.PATIENT, Role.URGENTISTE, Role.MEDECIN, Role.ADMIN};

    private final UrgenceService service;

    public UrgenceController(UrgenceService service) { this.service = service; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DetailAlerteDto signaler(HttpServletRequest req, @RequestBody NouvelleAlerteRequete r) {
        return service.signaler(Acces.exiger(req, Role.PATIENT), r);
    }

    @GetMapping("/miennes")
    public List<AlerteDto> miennes(HttpServletRequest req) {
        return service.miennes(Acces.exiger(req, Role.PATIENT));
    }

    /** File de régulation : ?filtre=actives (défaut) ou toutes. */
    @GetMapping
    public List<AlerteDto> file(HttpServletRequest req, @RequestParam(defaultValue = "actives") String filtre) {
        Acces.exiger(req, EQUIPE);
        return service.file(filtre);
    }

    /** Garde de l'opérateur connecté et nombre d'opérateurs en garde. */
    @GetMapping("/garde")
    public GardeDto garde(HttpServletRequest req) {
        return service.garde(Acces.exiger(req, EQUIPE));
    }

    @PutMapping("/garde")
    public GardeDto changerGarde(HttpServletRequest req, @RequestBody GardeRequete r) {
        return service.changerGarde(Acces.exiger(req, Role.URGENTISTE), r.enGarde());
    }

    @GetMapping("/{id}")
    public DetailAlerteDto detail(HttpServletRequest req, @PathVariable Long id) {
        return service.detail(Acces.exiger(req, TOUS), id);
    }

    @PostMapping("/{id}/messages")
    public DetailAlerteDto ecrire(HttpServletRequest req, @PathVariable Long id, @RequestBody MessageRequete r) {
        return service.ecrire(Acces.exiger(req, TOUS), id, r);
    }

    @PostMapping("/{id}/prise-en-charge")
    public DetailAlerteDto prendreEnCharge(HttpServletRequest req, @PathVariable Long id) {
        return service.prendreEnCharge(Acces.exiger(req, EQUIPE), id);
    }

    /** Étape d'ambulance : engagee, sur_place, transport, arrivee, annulee. */
    @PostMapping("/{id}/ambulance")
    public DetailAlerteDto ambulance(HttpServletRequest req, @PathVariable Long id, @RequestBody AmbulanceRequete r) {
        return service.ambulance(Acces.exiger(req, EQUIPE), id, r);
    }

    @PostMapping("/{id}/cloture")
    public DetailAlerteDto cloturer(HttpServletRequest req, @PathVariable Long id,
                                    @RequestBody(required = false) ClotureRequete r) {
        return service.cloturer(Acces.exiger(req, TOUS), id, r);
    }
}
