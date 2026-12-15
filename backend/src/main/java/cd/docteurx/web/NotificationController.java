package cd.docteurx.web;

import cd.docteurx.service.NotificationService;
import cd.docteurx.temps.DiffuseurTempsReel;
import cd.docteurx.web.dto.NotificationDtos.ListeNotificationsDto;
import cd.docteurx.web.dto.NotificationDtos.ResumeDto;
import cd.docteurx.web.dto.NotificationDtos.TicketDto;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final cd.docteurx.service.DemandeConsultationService demandes;

    private final NotificationService service;
    private final DiffuseurTempsReel diffuseur;

    public NotificationController(NotificationService service, DiffuseurTempsReel diffuseur, cd.docteurx.service.DemandeConsultationService demandes) {
        this.demandes = demandes;
        this.service = service;
        this.diffuseur = diffuseur;
    }

    /** Historique paginé : ?avant=<id>&filtre=messages|ordonnances|rendez_vous|compte|urgences|commandes&nonLues=true */
    @GetMapping
    public ListeNotificationsDto lister(HttpServletRequest request,
                                       @RequestParam(required = false) Long avant,
                                       @RequestParam(required = false) String filtre,
                                       @RequestParam(defaultValue = "false") boolean nonLues,
                                       @RequestParam(defaultValue = "20") int limite) {
        return service.lister(Acces.exigerCompte(request), avant, filtre, nonLues, limite);
    }

    /** Compteurs des pastilles du menu et statut du compte. */
    @GetMapping("/resume")
    public ResumeDto resume(HttpServletRequest request) {
        var u = Acces.exigerCompte(request);
        var r = service.resume(u);
        return u.getRole() == cd.docteurx.domain.Role.MEDECIN ? r.avecDemandes(demandes.compterPour(u)) : r;
    }

    @PostMapping("/{id}/lecture")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marquerLue(HttpServletRequest request, @PathVariable Long id) {
        service.marquerLue(Acces.exigerCompte(request), id);
    }

    @PostMapping("/lecture-toutes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marquerToutesLues(HttpServletRequest request) {
        service.marquerToutesLues(Acces.exigerCompte(request));
    }

    /** Ticket à usage unique (60 s) pour ouvrir le flux temps réel. */
    @PostMapping("/ticket")
    public TicketDto ticket(HttpServletRequest request) {
        return new TicketDto(diffuseur.emettreTicket(Acces.exigerCompte(request).getId()));
    }

    /** Flux Server-Sent Events : notification, message, urgence, compte. */
    @GetMapping(path = "/flux", produces = "text/event-stream")
    public SseEmitter flux(@RequestParam String ticket) {
        Long utilisateurId = diffuseur.consommerTicket(ticket);
        if (utilisateurId == null) throw ApiException.nonAuthentifie();
        return diffuseur.ouvrir(utilisateurId);
    }
}
