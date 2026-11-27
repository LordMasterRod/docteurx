package cd.docteurx.web;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.service.CommandeService;
import cd.docteurx.service.OfficineService;
import cd.docteurx.service.PaiementService;
import cd.docteurx.web.dto.PharmacieDtos.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Pharmacie en ligne.
 * <ul>
 *   <li>Patient : catalogue, devis par officine, commande, suivi, annulation, paiement Mobile Money.</li>
 *   <li>Pharmacien : fiche de l'officine et stock (même en attente de vérification), commandes et
 *       vérification des ordonnances (compte vérifié uniquement).</li>
 * </ul>
 */
@RestController
@RequestMapping("/api")
public class PharmacieController {

    private final OfficineService officines;
    private final CommandeService commandes;
    private final PaiementService paiements;

    public PharmacieController(OfficineService officines, CommandeService commandes, PaiementService paiements) {
        this.officines = officines;
        this.commandes = commandes;
        this.paiements = paiements;
    }

    /* ─────────── Patient ─────────── */

    @GetMapping("/medicaments")
    public List<ProduitDto> catalogue(HttpServletRequest req, @RequestParam(required = false) String categorie,
                                      @RequestParam(required = false) String q) {
        Acces.exigerCompte(req);
        return officines.catalogue(categorie, q);
    }

    @PostMapping("/commandes/devis")
    public List<DevisDto> devis(HttpServletRequest req, @RequestBody DevisRequete r) {
        Acces.exiger(req, Role.PATIENT);
        return officines.devis(r.lignes());
    }

    @PostMapping("/commandes")
    @ResponseStatus(HttpStatus.CREATED)
    public CommandeDto commander(HttpServletRequest req, @RequestBody CommandeRequete r) {
        return commandes.commander(Acces.exiger(req, Role.PATIENT), r);
    }

    @GetMapping("/commandes/miennes")
    public List<CommandeDto> miennes(HttpServletRequest req) {
        return commandes.miennes(Acces.exiger(req, Role.PATIENT));
    }

    @GetMapping("/commandes/ordonnances")
    public List<OrdonnanceJointeDto> ordonnances(HttpServletRequest req) {
        return commandes.ordonnancesUtilisables(Acces.exiger(req, Role.PATIENT));
    }

    @PostMapping("/commandes/{id}/annulation")
    public CommandeDto annuler(HttpServletRequest req, @PathVariable Long id, @RequestBody(required = false) MotifRequete r) {
        return commandes.annulerParPatient(Acces.exiger(req, Role.PATIENT), id, r);
    }

    @GetMapping("/paiements/config")
    public Map<String, Object> configPaiement(HttpServletRequest req) {
        Acces.exigerCompte(req);
        return Map.of("mobileMoney", paiements.mobileDisponible(),
                "fournisseur", paiements.fournisseur() == null ? "aucun" : paiements.fournisseur(),
                "operateurs", List.of("mpesa", "orange", "airtel", "afrimoney"));
    }

    @PostMapping("/commandes/{id}/paiements")
    @ResponseStatus(HttpStatus.CREATED)
    public PaiementDto payer(HttpServletRequest req, @PathVariable Long id, @RequestBody PaiementRequete r) {
        return paiements.payer(Acces.exiger(req, Role.PATIENT), id, r.operateur(), r.telephone());
    }

    /** Mode test uniquement : simule la validation (ou le refus) sur le téléphone. */
    @PostMapping("/paiements/{id}/simulation")
    public PaiementDto simuler(HttpServletRequest req, @PathVariable Long id, @RequestBody SimulationRequete r) {
        return paiements.simuler(Acces.exiger(req, Role.PATIENT), id, Boolean.TRUE.equals(r.accepte()));
    }

    /**
     * Rappel de l'agrégateur (public). Seule la référence est lue ; l'état est relu auprès de l'agrégateur.
     */
    @PostMapping("/paiements/rappel")
    public Map<String, String> rappel(@RequestBody(required = false) Map<String, Object> corps,
                                      @RequestParam(required = false) String reference) {
        Object ref = reference;
        if (ref == null && corps != null) {
            // FlexPay envoie « reference »/« Reference » (notre référence) et « orderNumber » (la sienne)
            for (String cle : new String[] {"reference", "orderNumber"})
                for (var e : corps.entrySet())
                    if (ref == null && e.getKey().equalsIgnoreCase(cle) && e.getValue() != null) ref = e.getValue();
        }
        paiements.rappel(ref == null ? null : ref.toString());
        return Map.of("statut", "recu");
    }

    /* ─────────── Pharmacien ─────────── */

    /** Fiche de l'officine : accessible même pendant la vérification du compte. */
    @GetMapping("/officine")
    public OfficineDto fiche(HttpServletRequest req) {
        return officines.fiche(Acces.exigerCompte(req, Role.PHARMACIEN));
    }

    @PutMapping("/officine")
    public OfficineDto majFiche(HttpServletRequest req, @RequestBody OfficineRequete r) {
        return officines.majFiche(Acces.exigerCompte(req, Role.PHARMACIEN), r);
    }

    @GetMapping("/officine/stock")
    public List<OffreDto> stock(HttpServletRequest req) {
        return officines.stock(Acces.exigerCompte(req, Role.PHARMACIEN));
    }

    @PutMapping("/officine/stock")
    public OffreDto majStock(HttpServletRequest req, @RequestBody OffreRequete r) {
        return officines.majOffre(Acces.exigerCompte(req, Role.PHARMACIEN), r);
    }

    /** filtre : a_traiter (défaut), en_cours, terminees, toutes. */
    @GetMapping("/officine/commandes")
    public List<CommandeDto> commandes(HttpServletRequest req, @RequestParam(required = false) String filtre) {
        return commandes.deLOfficine(pharmacien(req), filtre);
    }

    @GetMapping("/officine/commandes/{id}")
    public CommandeDto commande(HttpServletRequest req, @PathVariable Long id) {
        return commandes.detailPharmacien(pharmacien(req), id);
    }

    @PostMapping("/officine/commandes/{id}/acceptation")
    public CommandeDto accepter(HttpServletRequest req, @PathVariable Long id) {
        return commandes.accepter(pharmacien(req), id);
    }

    @PostMapping("/officine/commandes/{id}/refus")
    public CommandeDto refuser(HttpServletRequest req, @PathVariable Long id, @RequestBody MotifRequete r) {
        return commandes.refuser(pharmacien(req), id, r);
    }

    @PostMapping("/officine/commandes/{id}/annulation")
    public CommandeDto annulerPharmacien(HttpServletRequest req, @PathVariable Long id, @RequestBody MotifRequete r) {
        return commandes.annulerParPharmacien(pharmacien(req), id, r);
    }

    @PostMapping("/officine/commandes/{id}/expedition")
    public CommandeDto expedier(HttpServletRequest req, @PathVariable Long id) {
        return commandes.expedier(pharmacien(req), id);
    }

    @PostMapping("/officine/commandes/{id}/remise")
    public CommandeDto remettre(HttpServletRequest req, @PathVariable Long id, @RequestBody RemiseRequete r) {
        return commandes.remettre(pharmacien(req), id, r);
    }

    /** Vérification d'une ordonnance au comptoir, par son code. */
    @GetMapping("/officine/ordonnances/{code}")
    public OrdonnanceJointeDto verifier(HttpServletRequest req, @PathVariable String code) {
        return commandes.verifierOrdonnance(pharmacien(req), code);
    }

    private static Utilisateur pharmacien(HttpServletRequest req) { return Acces.exiger(req, Role.PHARMACIEN); }
}
