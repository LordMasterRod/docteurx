package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.service.ConversationService;
import cd.docteurx.web.dto.ConversationDtos.ConversationDto;
import cd.docteurx.web.dto.ConversationDtos.MessageDto;
import cd.docteurx.web.dto.ConversationDtos.NouveauMessageRequete;
import cd.docteurx.web.dto.ConversationDtos.NouvelleConversationRequete;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private final ConversationService service;
    private final cd.docteurx.service.DossierMedicalService dossiers;

    public ConversationController(ConversationService service, cd.docteurx.service.DossierMedicalService dossiers) {
        this.service = service;
        this.dossiers = dossiers;
    }

    /** Dossier complet du patient (médecin de la conversation uniquement). */
    @GetMapping("/{id}/dossier")
    public cd.docteurx.web.dto.DossierDtos.DossierCompletDto dossier(HttpServletRequest request, @PathVariable Long id) {
        return dossiers.dossier(Acces.exiger(request, Role.MEDECIN), id);
    }

    /** Pièce jointe d'une consultation (actuelle ou précédente) de ce patient. */
    @GetMapping("/{id}/dossier/fichiers/{messageId}")
    public org.springframework.http.ResponseEntity<byte[]> fichierDossier(HttpServletRequest request, @PathVariable Long id,
                                                                          @PathVariable Long messageId) {
        return reponseFichier(dossiers.fichier(Acces.exiger(request, Role.MEDECIN), id, messageId));
    }

    @GetMapping
    public List<ConversationDto> lister(HttpServletRequest request) {
        return service.lister(Acces.exiger(request, Role.PATIENT, Role.MEDECIN));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationDto ouvrir(HttpServletRequest request, @RequestBody NouvelleConversationRequete body) {
        return service.ouvrir(Acces.exiger(request, Role.PATIENT), body.medecinId());
    }

    @GetMapping("/{id}")
    public ConversationDto une(HttpServletRequest request, @PathVariable Long id) {
        return service.une(Acces.exiger(request, Role.PATIENT, Role.MEDECIN), id);
    }

    @GetMapping("/{id}/messages")
    public List<MessageDto> messages(HttpServletRequest request, @PathVariable Long id) {
        return service.messages(Acces.exiger(request, Role.PATIENT, Role.MEDECIN), id);
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageDto envoyer(HttpServletRequest request, @PathVariable Long id,
                              @RequestBody NouveauMessageRequete body) {
        Utilisateur utilisateur = Acces.exiger(request, Role.PATIENT, Role.MEDECIN);
        return service.envoyer(utilisateur, id, body.contenu());
    }

    /** Photo ou PDF joint à la conversation (base64). */
    @PostMapping("/{id}/fichiers")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageDto envoyerFichier(HttpServletRequest request, @PathVariable Long id,
                                     @RequestBody cd.docteurx.web.dto.ConversationDtos.FichierRequete body) {
        return service.envoyerFichier(Acces.exiger(request, Role.PATIENT, Role.MEDECIN), id, body);
    }

    @GetMapping("/{id}/messages/{messageId}/fichier")
    public org.springframework.http.ResponseEntity<byte[]> fichier(HttpServletRequest request, @PathVariable Long id,
                                                                   @PathVariable Long messageId) {
        return reponseFichier(service.fichier(Acces.exiger(request, Role.PATIENT, Role.MEDECIN), id, messageId));
    }

    private static org.springframework.http.ResponseEntity<byte[]> reponseFichier(Object[] f) {
        String nom = ((String) f[0]).replaceAll("[^A-Za-z0-9._ -]", "_");
        return org.springframework.http.ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType((String) f[1]))
                .header("Content-Disposition", "inline; filename=\"" + nom + "\"")
                .header("Cache-Control", "private, max-age=3600")
                .header("X-Content-Type-Options", "nosniff")
                .body((byte[]) f[2]);
    }
}
