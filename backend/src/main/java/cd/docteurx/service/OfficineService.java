package cd.docteurx.service;

import cd.docteurx.domain.*;
import cd.docteurx.repository.MedicamentRepository;
import cd.docteurx.repository.OfficineRepository;
import cd.docteurx.repository.OffreRepository;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.PharmacieDtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Officines : fiche et stock tenus par le pharmacien ; catalogue et devis vus par le patient.
 * Seules les officines ouvertes dont le pharmacien est vérifié sont proposées aux patients.
 */
@Service
public class OfficineService {

    private final OfficineRepository officines;
    private final OffreRepository offres;
    private final MedicamentRepository medicaments;
    private final MouvementStockService mouvements;
    private final AuditService audit;

    public OfficineService(OfficineRepository officines, OffreRepository offres, MedicamentRepository medicaments,
                           MouvementStockService mouvements, AuditService audit) {
        this.officines = officines;
        this.offres = offres;
        this.medicaments = medicaments;
        this.mouvements = mouvements;
        this.audit = audit;
    }

    /* ─────────── Pharmacien ─────────── */

    public Officine de(Utilisateur pharmacien) {
        return officines.findByPharmacienId(pharmacien.getId())
                .orElseThrow(() -> ApiException.introuvable("Officine"));
    }

    @Transactional(readOnly = true)
    public OfficineDto fiche(Utilisateur pharmacien) { return OfficineDto.de(de(pharmacien)); }

    @Transactional
    public OfficineDto majFiche(Utilisateur pharmacien, OfficineRequete r) {
        Officine o = de(pharmacien);
        String nom = texte(r.nom(), 120, true, "le nom de l'officine");
        String adresse = texte(r.adresse(), 250, true, "l'adresse");
        String commune = texte(r.commune(), 80, true, "la commune");
        String telephone = AuthService.telephoneObligatoire(r.telephone());
        String horaires = texte(r.horaires(), 120, false, "les horaires");
        String autorisation = texte(r.autorisation(), 60, false, "le numéro d'autorisation");
        int frais = r.fraisLivraison() == null ? o.getFraisLivraison() : r.fraisLivraison();
        if (frais < 0 || frais > 100_000) throw ApiException.requeteInvalide("Frais de livraison invalides (0 à 100 000 FC).");
        o.maj(nom, adresse, commune, telephone, horaires, autorisation,
                r.ouverte() == null ? o.isOuverte() : r.ouverte(),
                r.livraison() == null ? o.isLivraison() : r.livraison(), frais);
        audit.noter(pharmacien, GestionOfficineService.FICHE, "officine", o.getId(),
                "Fiche enregistrée · " + (o.isOuverte() ? "ouverte" : "fermée") + " aux commandes"
                        + (o.isLivraison() ? " · livraison " + o.getFraisLivraison() + " FC" : " · sans livraison"));
        return OfficineDto.de(o);
    }

    /** Catalogue commun et produits propres de l'officine (hors archivés), avec son prix et son stock quand il est renseigné. */
    @Transactional(readOnly = true)
    public List<OffreDto> stock(Utilisateur pharmacien) {
        Officine o = de(pharmacien);
        Map<Long, Offre> parMedicament = offres.findByOfficineIdOrderByMedicamentNomAsc(o.getId()).stream()
                .collect(Collectors.toMap(x -> x.getMedicament().getId(), x -> x));
        return medicaments.findAll().stream()
                .filter(m -> m.visiblePour(o.getId()) && !m.estArchive())
                .sorted(Comparator.comparing(Medicament::getNom, String.CASE_INSENSITIVE_ORDER))
                .map(m -> {
                    Offre x = parMedicament.get(m.getId());
                    return offreDto(m, x);
                }).toList();
    }

    public static OffreDto offreDto(Medicament m, Offre x) {
        return new OffreDto(m.getId(), m.getNom(), m.getCategorie(), m.getForme(), m.isSurOrdonnance(),
                x == null ? null : x.getPrix(), x == null ? 0 : x.getStock(), x == null ? null : x.getDelai(),
                x != null, x == null ? null : x.getMajLe(), m.getOfficine() != null,
                x == null ? null : x.getDelaiImportJours());
    }

    @Transactional
    public OffreDto majOffre(Utilisateur pharmacien, OffreRequete r) {
        Officine o = de(pharmacien);
        if (r.medicamentId() == null) throw ApiException.requeteInvalide("Choisissez un médicament.");
        Medicament m = medicaments.findById(r.medicamentId()).filter(x -> x.visiblePour(o.getId()) && !x.estArchive())
                .orElseThrow(() -> ApiException.introuvable("Médicament"));
        if (r.prix() == null || r.prix() < 50 || r.prix() > 10_000_000)
            throw ApiException.requeteInvalide("Indiquez un prix en francs congolais (50 FC au moins).");
        int stock = r.stock() == null ? 0 : r.stock();
        if (stock < 0 || stock > 100_000) throw ApiException.requeteInvalide("Stock invalide.");
        String delai = texte(r.delai(), 60, false, "le délai");
        var existante = offres.findByOfficineIdAndMedicamentId(o.getId(), m.getId());
        Offre x = existante.orElseGet(() -> offres.save(new Offre(o, m, r.prix(), 0)));
        int avant = existante.isPresent() ? x.getStock() : 0, ancienPrix = x.getPrix();
        x.maj(r.prix(), stock, stock > 0 ? null : delai);
        Integer jours = r.importJours();
        if (jours != null && (jours < 0 || jours > 120)) throw ApiException.requeteInvalide("Délai d'importation : 1 à 120 jours.");
        boolean importAvant = x.estImportation();
        x.importation(jours);
        if (importAvant != x.estImportation() || x.estImportation())
            audit.noter(pharmacien, GestionOfficineService.STOCK, "officine", o.getId(), m.getNom()
                    + (x.estImportation() ? " · spécialité étrangère sur commande, livraison sous " + jours + " jours" : " · n'est plus proposé sur importation"));
        if (existante.isEmpty()) {
            mouvements.noter(x, cd.docteurx.domain.MouvementStock.REFERENCEMENT, stock, "Référencement", pharmacien, null);
            audit.noter(pharmacien, GestionOfficineService.STOCK, "officine", o.getId(),
                    m.getNom() + " référencé · " + r.prix() + " FC · stock " + stock);
        } else {
            mouvements.noter(x, cd.docteurx.domain.MouvementStock.INVENTAIRE, stock - avant, "Mise à jour depuis le tableau de stock", pharmacien, null);
            if (avant != stock || ancienPrix != r.prix())
                audit.noter(pharmacien, GestionOfficineService.STOCK, "officine", o.getId(), m.getNom()
                        + (ancienPrix != r.prix() ? " · prix " + ancienPrix + " → " + r.prix() + " FC" : "")
                        + (avant != stock ? " · stock " + avant + " → " + stock : ""));
        }
        return offreDto(m, x);
    }

    /* ─────────── Patient ─────────── */

    /** Catalogue : pour chaque médicament, le meilleur prix parmi les officines qui l'ont en stock. */
    @Transactional(readOnly = true)
    public List<ProduitDto> catalogue(String categorie, String recherche) {
        String q = recherche == null ? "" : recherche.trim().toLowerCase(Locale.ROOT);
        Map<Long, List<Offre>> parMedicament = offres.findAllByOrderByPrixAsc().stream()
                .filter(x -> x.getOfficine().disponible())
                .collect(Collectors.groupingBy(x -> x.getMedicament().getId()));
        return medicaments.findAllByOrderByIdAsc().stream()
                .filter(m -> !m.estArchive())
                .filter(m -> categorie == null || categorie.isBlank() || m.getCategorie().equalsIgnoreCase(categorie))
                .filter(m -> q.isEmpty() || m.getNom().toLowerCase(Locale.ROOT).contains(q)
                        || m.getCategorie().toLowerCase(Locale.ROOT).contains(q))
                .map(m -> {
                    List<Offre> liste = parMedicament.getOrDefault(m.getId(), List.of());
                    List<Offre> enStock = liste.stream().filter(x -> x.getStock() > 0).toList();
                    List<Offre> importables = liste.stream().filter(Offre::estImportation).toList();
                    List<Offre> base = !enStock.isEmpty() ? enStock : !importables.isEmpty() ? importables : liste;
                    Integer min = base.stream().map(Offre::getPrix).min(Integer::compare).orElse(null);
                    String delai = enStock.isEmpty() ? liste.stream().map(Offre::getDelai).filter(Objects::nonNull).findFirst().orElse(null) : null;
                    // Pas en stock au pays mais disponible sur importation : délai le plus court proposé
                    Integer importJours = enStock.isEmpty() ? importables.stream().map(Offre::getDelaiImportJours)
                            .filter(Objects::nonNull).min(Integer::compare).orElse(null) : null;
                    return new ProduitDto(m.getId(), m.getNom(), m.getCategorie(), m.getForme(), m.isSurOrdonnance(),
                            min, enStock.isEmpty() ? importables.size() : enStock.size(), !enStock.isEmpty(), delai, importJours);
                })
                .filter(p -> p.prixMin() != null)
                .toList();
    }

    /** Officines capables de servir le panier, les complètes d'abord, puis par prix. */
    @Transactional(readOnly = true)
    public List<DevisDto> devis(List<LigneRequete> lignes) {
        Map<Long, Integer> panier = panier(lignes);
        List<DevisDto> res = new ArrayList<>();
        for (Officine o : officines.findAllByOrderByNomAsc()) {
            if (!o.disponible()) continue;
            Map<Long, Offre> stock = offres.findByOfficineIdOrderByMedicamentNomAsc(o.getId()).stream()
                    .collect(Collectors.toMap(x -> x.getMedicament().getId(), x -> x));
            int sousTotal = 0;
            Integer importJours = null;
            List<String> manquants = new ArrayList<>();
            for (var e : panier.entrySet()) {
                Offre x = stock.get(e.getKey());
                if (x != null && x.getMedicament().estArchive()) x = null;
                if (x == null || !x.peutServir(e.getValue())) {
                    manquants.add(x != null ? x.getMedicament().getNom() + " (" + x.getStock() + " en stock)"
                            : medicaments.findById(e.getKey()).map(Medicament::getNom).orElse("Médicament"));
                } else {
                    sousTotal += x.getPrix() * e.getValue();
                    if (x.getStock() < e.getValue())
                        importJours = importJours == null ? x.getDelaiImportJours() : Math.max(importJours, x.getDelaiImportJours());
                }
            }
            if (manquants.size() == panier.size()) continue;
            res.add(new DevisDto(o.getId(), o.getNom(), o.getAdresse(), o.getCommune(), o.getHoraires(),
                    o.isLivraison(), o.getFraisLivraison(), sousTotal, manquants.isEmpty(), manquants, importJours));
        }
        // Complètes d'abord ; à prix comparable, celles qui ont tout en stock avant celles qui doivent importer
        res.sort(Comparator.comparing((DevisDto d) -> !d.complet()).thenComparing(d -> d.importJours() != null)
                .thenComparing(DevisDto::sousTotal));
        return res;
    }

    static Map<Long, Integer> panier(List<LigneRequete> lignes) {
        if (lignes == null || lignes.isEmpty()) throw ApiException.requeteInvalide("Votre panier est vide.");
        Map<Long, Integer> panier = new LinkedHashMap<>();
        for (LigneRequete l : lignes) {
            if (l.medicamentId() == null) throw ApiException.requeteInvalide("Médicament manquant.");
            if (l.quantite() < 1 || l.quantite() > 20) throw ApiException.requeteInvalide("Quantité invalide (1 à 20).");
            panier.merge(l.medicamentId(), l.quantite(), Integer::sum);
        }
        if (panier.size() > 30) throw ApiException.requeteInvalide("Trop d'articles dans une seule commande.");
        return panier;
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
