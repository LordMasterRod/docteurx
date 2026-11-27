package cd.docteurx.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.service.GestionOfficineService;
import cd.docteurx.web.dto.AuditDtos.EntreeAuditDto;
import cd.docteurx.web.dto.GestionDtos.*;
import cd.docteurx.web.dto.PharmacieDtos.OffreDto;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Gestion de l'officine par son pharmacien : catégories, produits, ajustements de stock, journal.
 * Accessible pendant la vérification du compte (l'officine reste invisible des patients jusqu'à l'approbation).
 */
@RestController
@RequestMapping("/api/officine")
public class GestionOfficineController {

    private final GestionOfficineService service;

    public GestionOfficineController(GestionOfficineService service) { this.service = service; }

    /* ── Catégories ── */

    @GetMapping("/categories")
    public List<CategorieDto> categories(HttpServletRequest req) { return service.categories(ph(req)); }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategorieDto creerCategorie(HttpServletRequest req, @RequestBody CategorieRequete r) { return service.creerCategorie(ph(req), r); }

    @PutMapping("/categories/{id}")
    public CategorieDto majCategorie(HttpServletRequest req, @PathVariable Long id, @RequestBody CategorieRequete r) {
        return service.majCategorie(ph(req), id, r);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimerCategorie(HttpServletRequest req, @PathVariable Long id) { service.supprimerCategorie(ph(req), id); }

    /* ── Produits propres ── */

    @GetMapping("/produits")
    public List<ProduitOfficineDto> produits(HttpServletRequest req) { return service.produits(ph(req)); }

    @PostMapping("/produits")
    @ResponseStatus(HttpStatus.CREATED)
    public ProduitOfficineDto creerProduit(HttpServletRequest req, @RequestBody ProduitRequete r) { return service.creerProduit(ph(req), r); }

    @PutMapping("/produits/{id}")
    public ProduitOfficineDto majProduit(HttpServletRequest req, @PathVariable Long id, @RequestBody ProduitRequete r) {
        return service.majProduit(ph(req), id, r);
    }

    @DeleteMapping("/produits/{id}")
    public SuppressionDto supprimerProduit(HttpServletRequest req, @PathVariable Long id) { return service.supprimerProduit(ph(req), id); }

    @PostMapping("/produits/{id}/restauration")
    public ProduitOfficineDto restaurer(HttpServletRequest req, @PathVariable Long id) { return service.restaurerProduit(ph(req), id); }

    /* ── Stock ── */

    @PostMapping("/stock/{medicamentId}/mouvements")
    public OffreDto ajuster(HttpServletRequest req, @PathVariable Long medicamentId, @RequestBody MouvementRequete r) {
        return service.ajuster(ph(req), medicamentId, r);
    }

    @DeleteMapping("/stock/{medicamentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dereferencer(HttpServletRequest req, @PathVariable Long medicamentId) { service.dereferencer(ph(req), medicamentId); }

    @GetMapping("/mouvements")
    public List<MouvementDto> mouvements(HttpServletRequest req, @RequestParam(required = false) Long medicamentId,
                                         @RequestParam(required = false) String type, @RequestParam(required = false) Long avant,
                                         @RequestParam(defaultValue = "100") int limite) {
        return service.mouvements(ph(req), medicamentId, type, avant, limite);
    }

    /* ── Journal de la pharmacie ── */

    @GetMapping("/journal")
    public List<EntreeAuditDto> journal(HttpServletRequest req, @RequestParam(required = false) Long avant,
                                        @RequestParam(required = false) String q, @RequestParam(defaultValue = "100") int limite) {
        return service.journal(ph(req), avant, q, limite);
    }

    private static Utilisateur ph(HttpServletRequest req) { return Acces.exigerCompte(req, Role.PHARMACIEN); }
}
