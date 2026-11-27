package cd.docteurx.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cd.docteurx.domain.CategorieProduit;
import cd.docteurx.domain.Medicament;
import cd.docteurx.domain.MouvementStock;
import cd.docteurx.domain.Officine;
import cd.docteurx.domain.Offre;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.CategorieProduitRepository;
import cd.docteurx.repository.MedicamentRepository;
import cd.docteurx.repository.MouvementStockRepository;
import cd.docteurx.repository.OffreRepository;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.AuditDtos.EntreeAuditDto;
import cd.docteurx.web.dto.GestionDtos.*;
import cd.docteurx.web.dto.PharmacieDtos.OffreDto;

/**
 * Gestion de l'officine par son pharmacien : catégories et produits propres, ajustements de stock
 * (entrées, sorties, inventaires) et journal de la pharmacie. Toute action est tracée.
 */
@Service
public class GestionOfficineService {

    /** Actions du journal propres à la pharmacie. */
    public static final String CATEGORIE = "officine_categorie", PRODUIT = "officine_produit",
            STOCK = "officine_stock", FICHE = "officine_fiche";

    private final OfficineService officines;
    private final CategorieProduitRepository categories;
    private final MedicamentRepository medicaments;
    private final OffreRepository offres;
    private final MouvementStockRepository mouvementsRepo;
    private final MouvementStockService mouvements;
    private final AuditService audit;

    public GestionOfficineService(OfficineService officines, CategorieProduitRepository categories,
                                  MedicamentRepository medicaments, OffreRepository offres,
                                  MouvementStockRepository mouvementsRepo, MouvementStockService mouvements, AuditService audit) {
        this.officines = officines;
        this.categories = categories;
        this.medicaments = medicaments;
        this.offres = offres;
        this.mouvementsRepo = mouvementsRepo;
        this.mouvements = mouvements;
        this.audit = audit;
    }

    /* ─────────── Catégories ─────────── */

    /** Catégories du catalogue commun (lecture seule) puis celles de l'officine. */
    @Transactional(readOnly = true)
    public List<CategorieDto> categories(Utilisateur ph) {
        Officine o = officines.de(ph);
        Map<String, CategorieDto> res = new LinkedHashMap<>();
        for (String c : medicaments.categoriesCommunes())
            res.put(c.toLowerCase(Locale.ROOT), new CategorieDto(null, c, null, false, medicaments.compterDansCategorie(o.getId(), c)));
        List<CategorieDto> propres = new ArrayList<>();
        for (CategorieProduit c : categories.findByOfficineIdOrderByNomAsc(o.getId()))
            propres.add(CategorieDto.de(c, medicaments.compterDansCategorie(o.getId(), c.getNom())));
        List<CategorieDto> l = new ArrayList<>(res.values());
        l.addAll(propres);
        return l;
    }

    @Transactional
    public CategorieDto creerCategorie(Utilisateur ph, CategorieRequete r) {
        Officine o = officines.de(ph);
        String nom = texte(r.nom(), 60, true, "le nom de la catégorie");
        String description = texte(r.description(), 200, false, "la description");
        verifierNomCategorieLibre(o, nom, null);
        CategorieProduit c = categories.save(new CategorieProduit(o, nom, description));
        tracer(ph, o, CATEGORIE, "Catégorie créée : " + nom);
        return CategorieDto.de(c, 0);
    }

    @Transactional
    public CategorieDto majCategorie(Utilisateur ph, Long id, CategorieRequete r) {
        Officine o = officines.de(ph);
        CategorieProduit c = categorie(o, id);
        String nom = texte(r.nom(), 60, true, "le nom de la catégorie");
        String description = texte(r.description(), 200, false, "la description");
        verifierNomCategorieLibre(o, nom, c.getId());
        String ancien = c.getNom();
        if (!ancien.equals(nom)) {
            // Les produits de l'officine suivent le nouveau nom
            for (Medicament m : medicaments.findByOfficineIdOrderByNomAsc(o.getId()))
                if (m.getCategorie().equalsIgnoreCase(ancien)) m.setCategorie(nom);
        }
        c.maj(nom, description);
        tracer(ph, o, CATEGORIE, ancien.equals(nom) ? "Catégorie modifiée : " + nom : "Catégorie renommée : " + ancien + " → " + nom);
        return CategorieDto.de(c, medicaments.compterDansCategorie(o.getId(), nom));
    }

    @Transactional
    public void supprimerCategorie(Utilisateur ph, Long id) {
        Officine o = officines.de(ph);
        CategorieProduit c = categorie(o, id);
        long n = medicaments.compterDansCategorie(o.getId(), c.getNom());
        if (n > 0) throw ApiException.conflit("Cette catégorie contient " + n + " produit(s) : déplacez-les d'abord dans une autre catégorie.");
        categories.delete(c);
        tracer(ph, o, CATEGORIE, "Catégorie supprimée : " + c.getNom());
    }

    /* ─────────── Produits de l'officine ─────────── */

    @Transactional(readOnly = true)
    public List<ProduitOfficineDto> produits(Utilisateur ph) {
        Officine o = officines.de(ph);
        return medicaments.findByOfficineIdOrderByNomAsc(o.getId()).stream()
                .sorted(Comparator.comparing(Medicament::estArchive).thenComparing(Medicament::getNom, String.CASE_INSENSITIVE_ORDER))
                .map(m -> produitDto(o, m)).toList();
    }

    @Transactional
    public ProduitOfficineDto creerProduit(Utilisateur ph, ProduitRequete r) {
        Officine o = officines.de(ph);
        String nom = texte(r.nom(), 120, true, "le nom du produit");
        verifierNomProduitLibre(o, nom, null);
        String categorie = categorieExistante(o, r.categorie());
        String forme = texte(r.forme(), 100, false, "la forme");
        String description = texte(r.description(), 300, false, "la description");
        int prix = prix(r.prix());
        int stock = r.stock() == null ? 0 : r.stock();
        if (stock < 0 || stock > 100_000) throw ApiException.requeteInvalide("Stock initial invalide (0 à 100 000).");
        Medicament m = medicaments.save(Medicament.propre(o, nom, categorie, forme, Boolean.TRUE.equals(r.surOrdonnance()), description, prix));
        Offre x = offres.save(new Offre(o, m, prix, stock));
        x.maj(prix, stock, stock > 0 ? null : texte(r.delai(), 60, false, "le délai"));
        x.importation(importJours(r.importJours()));
        mouvements.noter(x, MouvementStock.REFERENCEMENT, stock, "Création du produit", ph, null);
        tracer(ph, o, PRODUIT, "Produit créé : " + nom + " · " + categorie + " · " + prix + " FC · stock " + stock);
        return produitDto(o, m);
    }

    @Transactional
    public ProduitOfficineDto majProduit(Utilisateur ph, Long id, ProduitRequete r) {
        Officine o = officines.de(ph);
        Medicament m = produit(o, id);
        String nom = texte(r.nom(), 120, true, "le nom du produit");
        verifierNomProduitLibre(o, nom, m.getId());
        String categorie = categorieExistante(o, r.categorie());
        int prix = prix(r.prix());
        m.maj(nom, categorie, texte(r.forme(), 100, false, "la forme"), Boolean.TRUE.equals(r.surOrdonnance()),
                texte(r.description(), 300, false, "la description"), prix);
        Offre x = offres.findByOfficineIdAndMedicamentId(o.getId(), m.getId())
                .orElseGet(() -> offres.save(new Offre(o, m, prix, 0)));
        int ancienPrix = x.getPrix();
        x.maj(prix, x.getStock(), x.getStock() > 0 ? null : texte(r.delai(), 60, false, "le délai"));
        x.importation(importJours(r.importJours()));
        tracer(ph, o, PRODUIT, "Produit modifié : " + nom + (ancienPrix != prix ? " · prix " + ancienPrix + " → " + prix + " FC" : ""));
        return produitDto(o, m);
    }

    /** Jamais vendu : supprimé. Déjà vendu : archivé (retiré de la vente, gardé pour l'historique). */
    @Transactional
    public SuppressionDto supprimerProduit(Utilisateur ph, Long id) {
        Officine o = officines.de(ph);
        Medicament m = produit(o, id);
        if (medicaments.compterVentes(m.getId()) == 0) {
            offres.findByOfficineIdAndMedicamentId(o.getId(), m.getId()).ifPresent(offres::delete);
            mouvementsRepo.supprimerDuProduit(m.getId());
            medicaments.delete(m);
            tracer(ph, o, PRODUIT, "Produit supprimé : " + m.getNom());
            return new SuppressionDto("supprime", m.getNom() + " a été supprimé.");
        }
        m.setArchive(true);
        tracer(ph, o, PRODUIT, "Produit archivé (déjà commandé) : " + m.getNom());
        return new SuppressionDto("archive", m.getNom() + " a déjà été commandé : il est archivé (retiré de la vente) et reste dans l'historique.");
    }

    @Transactional
    public ProduitOfficineDto restaurerProduit(Utilisateur ph, Long id) {
        Officine o = officines.de(ph);
        Medicament m = produit(o, id);
        if (!m.estArchive()) throw ApiException.conflit("Ce produit est déjà en vente.");
        verifierNomProduitLibre(o, m.getNom(), m.getId());
        m.setArchive(false);
        tracer(ph, o, PRODUIT, "Produit remis en vente : " + m.getNom());
        return produitDto(o, m);
    }

    /* ─────────── Stock ─────────── */

    /** Entrée (réception), sortie (perte, casse, péremption…) ou inventaire (stock compté). */
    @Transactional
    public OffreDto ajuster(Utilisateur ph, Long medicamentId, MouvementRequete r) {
        Officine o = officines.de(ph);
        Medicament m = medicaments.findById(medicamentId).filter(x -> x.visiblePour(o.getId()))
                .orElseThrow(() -> ApiException.introuvable("Produit"));
        Offre x = offres.findByOfficineIdAndMedicamentId(o.getId(), m.getId())
                .orElseThrow(() -> ApiException.conflit("Référencez d'abord " + m.getNom() + " avec son prix."));
        String type = r.type() == null ? "" : r.type().trim();
        Integer q = r.quantite();
        String motif = texte(r.motif(), 200, false, "le motif");
        int avant = x.getStock();
        int apres;
        switch (type) {
            case MouvementStock.ENTREE -> {
                if (q == null || q < 1 || q > 100_000) throw ApiException.requeteInvalide("Indiquez la quantité reçue (1 à 100 000).");
                apres = avant + q;
            }
            case MouvementStock.SORTIE -> {
                if (q == null || q < 1) throw ApiException.requeteInvalide("Indiquez la quantité sortie.");
                if (q > avant) throw ApiException.requeteInvalide("Sortie impossible : " + avant + " en stock.");
                if (motif == null) throw ApiException.requeteInvalide("Indiquez le motif de la sortie (périmé, cassé, perdu…).");
                apres = avant - q;
            }
            case MouvementStock.INVENTAIRE -> {
                if (q == null || q < 0 || q > 100_000) throw ApiException.requeteInvalide("Indiquez le stock compté (0 à 100 000).");
                apres = q;
            }
            default -> throw ApiException.requeteInvalide("Type de mouvement inconnu : entrée, sortie ou inventaire.");
        }
        if (apres > 100_000) throw ApiException.requeteInvalide("Stock trop élevé (100 000 au plus).");
        x.maj(x.getPrix(), apres, apres > 0 ? null : x.getDelai());
        int variation = apres - avant;
        if (MouvementStock.INVENTAIRE.equals(type) && variation == 0)
            mouvementsRepo.save(new MouvementStock(o, m, type, 0, apres, motif == null ? "Inventaire : stock conforme" : motif, ph, null));
        else mouvements.noter(x, type, variation, motif, ph, null);
        tracer(ph, o, STOCK, m.getNom() + " · " + libelle(type) + " · " + avant + " → " + apres + (motif == null ? "" : " · " + motif));
        return OfficineService.offreDto(m, x);
    }

    /** Ne plus vendre un article du catalogue commun (le stock et l'historique restent tracés). */
    @Transactional
    public void dereferencer(Utilisateur ph, Long medicamentId) {
        Officine o = officines.de(ph);
        Offre x = offres.findByOfficineIdAndMedicamentId(o.getId(), medicamentId)
                .orElseThrow(() -> ApiException.introuvable("Produit référencé"));
        if (x.getMedicament().getOfficine() != null)
            throw ApiException.requeteInvalide("Pour un produit créé par votre officine, utilisez « Supprimer » dans Produits.");
        offres.delete(x);
        tracer(ph, o, STOCK, x.getMedicament().getNom() + " retiré de la vente (stock " + x.getStock() + ")");
    }

    @Transactional(readOnly = true)
    public List<MouvementDto> mouvements(Utilisateur ph, Long medicamentId, String type, Long avant, int limite) {
        return mouvements.chercher(officines.de(ph).getId(), medicamentId, type, avant, limite);
    }

    /* ─────────── Journal ─────────── */

    @Transactional(readOnly = true)
    public List<EntreeAuditDto> journal(Utilisateur ph, Long avant, String q, int limite) {
        Officine o = officines.de(ph);
        return audit.rechercherOfficine(o.getId(), o.getPharmacien().getId(), avant, q, limite);
    }

    /* ─────────── interne ─────────── */

    private ProduitOfficineDto produitDto(Officine o, Medicament m) {
        Offre x = offres.findByOfficineIdAndMedicamentId(o.getId(), m.getId()).orElse(null);
        return new ProduitOfficineDto(m.getId(), m.getNom(), m.getCategorie(), m.getForme(), m.isSurOrdonnance(),
                m.getDescription(), x == null ? m.getPrix() : x.getPrix(), x == null ? 0 : x.getStock(),
                x == null ? null : x.getDelai(), m.estArchive(), medicaments.compterVentes(m.getId()), m.getCreeLe(),
                x == null ? null : x.getDelaiImportJours());
    }

    private Medicament produit(Officine o, Long id) {
        return medicaments.findById(id)
                .filter(m -> m.getOfficine() != null && m.getOfficine().getId().equals(o.getId()))
                .orElseThrow(() -> ApiException.introuvable("Produit"));
    }

    private CategorieProduit categorie(Officine o, Long id) {
        return categories.findByIdAndOfficineId(id, o.getId()).orElseThrow(() -> ApiException.introuvable("Catégorie"));
    }

    /** La catégorie choisie doit exister : catalogue commun ou catégorie de l'officine (casse d'origine). */
    private String categorieExistante(Officine o, String brut) {
        String c = texte(brut, 60, true, "la catégorie");
        for (String commune : medicaments.categoriesCommunes()) if (commune.equalsIgnoreCase(c)) return commune;
        return categories.findByOfficineIdAndNomIgnoreCase(o.getId(), c).map(CategorieProduit::getNom)
                .orElseThrow(() -> ApiException.requeteInvalide("Catégorie inconnue : créez-la d'abord dans « Catégories »."));
    }

    private void verifierNomCategorieLibre(Officine o, String nom, Long sauf) {
        if (medicaments.categoriesCommunes().stream().anyMatch(c -> c.equalsIgnoreCase(nom)))
            throw ApiException.conflit("« " + nom + " » existe déjà dans le catalogue commun : utilisez-la directement.");
        categories.findByOfficineIdAndNomIgnoreCase(o.getId(), nom).filter(c -> !c.getId().equals(sauf))
                .ifPresent(c -> { throw ApiException.conflit("Vous avez déjà une catégorie « " + c.getNom() + " »."); });
    }

    private void verifierNomProduitLibre(Officine o, String nom, Long sauf) {
        for (Medicament m : medicaments.homonymes(nom, o.getId())) {
            if (m.getId().equals(sauf) || m.estArchive()) continue;
            throw ApiException.conflit(m.getOfficine() == null
                    ? "« " + m.getNom() + " » existe dans le catalogue commun : référencez-le depuis Stock au lieu de le recréer."
                    : "Vous avez déjà un produit « " + m.getNom() + " ».");
        }
    }

    private static Integer importJours(Integer j) {
        if (j == null || j == 0) return null;
        if (j < 0 || j > 120) throw ApiException.requeteInvalide("Délai d'importation : 1 à 120 jours.");
        return j;
    }

    private static int prix(Integer p) {
        if (p == null || p < 50 || p > 10_000_000) throw ApiException.requeteInvalide("Indiquez un prix en francs congolais (50 FC au moins).");
        return p;
    }

    static String libelle(String type) {
        return switch (type) {
            case MouvementStock.ENTREE -> "entrée";
            case MouvementStock.SORTIE -> "sortie";
            case MouvementStock.INVENTAIRE -> "inventaire";
            case MouvementStock.VENTE -> "vente";
            case MouvementStock.RETOUR -> "retour";
            default -> "référencement";
        };
    }

    private void tracer(Utilisateur ph, Officine o, String action, String detail) {
        audit.noter(ph, action, "officine", o.getId(), detail);
    }

    private static String texte(String t, int max, boolean obligatoire, String quoi) {
        String v = t == null ? "" : t.trim().replaceAll("\\s+", " ");
        if (v.isEmpty()) {
            if (obligatoire) throw ApiException.requeteInvalide("Indiquez " + quoi + ".");
            return null;
        }
        if (v.length() > max) throw ApiException.requeteInvalide("Texte trop long pour " + quoi + " (" + max + " caractères au plus).");
        return v;
    }
}
