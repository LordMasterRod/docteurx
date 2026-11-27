package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.service.CompteService;
import cd.docteurx.web.dto.CompteDtos.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Vérification des comptes médecins et pharmaciens (administration ou autorité de contrôle), et profil tenu par le médecin. */
@RestController
@RequestMapping("/api")
public class CompteController {

    /** Vérification des comptes pros : l'administration de la plateforme ou l'autorité de contrôle. */
    private static final Role[] VERIFICATEURS = {Role.ADMIN, Role.CONTROLEUR};

    private final CompteService service;

    public CompteController(CompteService service) { this.service = service; }

    /* ── Administration ── */

    @GetMapping("/admin/comptes")
    public List<CompteProDto> lister(HttpServletRequest req,
                                     @RequestParam(defaultValue = "en_attente") String statut,
                                     @RequestParam(required = false) String q) {
        Acces.exiger(req, VERIFICATEURS);
        return service.lister(statut, q);
    }

    @GetMapping("/admin/comptes/{id}")
    public DetailCompteDto detail(HttpServletRequest req, @PathVariable Long id) {
        Acces.exiger(req, VERIFICATEURS);
        return service.detail(id);
    }

    @PostMapping("/admin/comptes/{id}/approbation")
    public CompteProDto approuver(HttpServletRequest req, @PathVariable Long id) {
        return service.approuver(Acces.exiger(req, VERIFICATEURS), id);
    }

    @PostMapping("/admin/comptes/{id}/refus")
    public CompteProDto refuser(HttpServletRequest req, @PathVariable Long id, @RequestBody DecisionRequete r) {
        return service.refuser(Acces.exiger(req, VERIFICATEURS), id, r);
    }

    @PostMapping("/admin/comptes/{id}/suspension")
    public CompteProDto suspendre(HttpServletRequest req, @PathVariable Long id, @RequestBody DecisionRequete r) {
        return service.suspendre(Acces.exiger(req, VERIFICATEURS), id, r);
    }

    @PostMapping("/admin/comptes/{id}/reactivation")
    public CompteProDto reactiver(HttpServletRequest req, @PathVariable Long id) {
        return service.reactiver(Acces.exiger(req, VERIFICATEURS), id);
    }

    /* ── Profil du médecin (accessible même avant validation) ── */

    @GetMapping("/medecins/moi")
    public ProfilMedecinDto profil(HttpServletRequest req) {
        return service.profil(Acces.exigerCompte(req, Role.MEDECIN));
    }

    @PutMapping("/medecins/moi")
    public ProfilMedecinDto majProfil(HttpServletRequest req, @RequestBody ProfilRequete r) {
        return service.majProfil(Acces.exigerCompte(req, Role.MEDECIN), r);
    }

    @PostMapping("/medecins/moi/soumission")
    public ProfilMedecinDto resoumettre(HttpServletRequest req) {
        return service.resoumettre(Acces.exigerCompte(req, Role.MEDECIN));
    }

    /** Se mettre disponible / indisponible : réservé aux comptes validés. */
    @PutMapping("/medecins/moi/disponibilite")
    public ProfilMedecinDto disponibilite(HttpServletRequest req, @RequestBody DisponibiliteRequete r) {
        return service.disponibilite(Acces.exiger(req, Role.MEDECIN), r);
    }
}
