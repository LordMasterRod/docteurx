package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.service.AppelService;
import cd.docteurx.web.dto.AppelDtos.AppelDto;
import cd.docteurx.web.dto.AppelDtos.ConfigDto;
import cd.docteurx.web.dto.AppelDtos.NouvelAppelRequete;
import cd.docteurx.web.dto.AppelDtos.ReponseRequete;
import cd.docteurx.web.dto.AppelDtos.SignalRequete;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/appels")
public class AppelController {

    private final AppelService service;

    public AppelController(AppelService service) { this.service = service; }

    private static Utilisateur participant(HttpServletRequest r) {
        return Acces.exiger(r, Role.PATIENT, Role.MEDECIN, Role.URGENTISTE, Role.ADMIN);
    }

    @GetMapping("/config")
    public ConfigDto config(HttpServletRequest request) {
        participant(request);
        return service.config();
    }

    @GetMapping("/actifs")
    public List<AppelDto> actifs(HttpServletRequest request) { return service.actifs(participant(request)); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> lancer(HttpServletRequest request, @RequestBody NouvelAppelRequete body) {
        Utilisateur u = participant(request);
        AppelDto appel = service.lancer(u, body.conversationId(), body.alerteId(), body.type());
        return Map.of("appel", appel, "joignable", service.joignable(appel.correspondantId()));
    }

    @GetMapping("/{id}")
    public AppelDto detail(HttpServletRequest request, @PathVariable Long id) {
        return service.detail(participant(request), id);
    }

    @PostMapping("/{id}/reponse")
    public AppelDto repondre(HttpServletRequest request, @PathVariable Long id, @RequestBody ReponseRequete body) {
        return service.repondre(participant(request), id, body.accepte());
    }

    @PostMapping("/{id}/signal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void signal(HttpServletRequest request, @PathVariable Long id, @RequestBody SignalRequete body) {
        service.signal(participant(request), id, body.type(), body.donnees());
    }

    @PostMapping("/{id}/fin")
    public AppelDto terminer(HttpServletRequest request, @PathVariable Long id,
                             @RequestParam(defaultValue = "false") boolean echec) {
        return service.terminer(participant(request), id, echec);
    }
}
