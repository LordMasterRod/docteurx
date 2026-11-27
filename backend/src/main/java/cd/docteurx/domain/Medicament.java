package cd.docteurx.domain;

import java.time.Instant;

import jakarta.persistence.*;

/**
 * Article vendu en pharmacie. Sans officine : catalogue commun que toutes les pharmacies peuvent référencer.
 * Avec une officine : produit créé par ce pharmacien (parapharmacie, hygiène, produit local…), vendu par lui seul.
 */
@Entity
@Table(name = "medicament")
public class Medicament {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nom;

    @Column(nullable = false, length = 60)
    private String categorie;

    /** Prix indicatif en francs congolais. */
    @Column(nullable = false)
    private int prix;

    @Column(nullable = false, length = 100)
    private String pharmacie;

    @Column(name = "en_stock", nullable = false)
    private boolean enStock;

    @Column(name = "sur_ordonnance", nullable = false)
    private boolean surOrdonnance;

    @Column(length = 100)
    private String forme;

    /** Délai de réapprovisionnement quand l'article est en rupture. */
    @Column(length = 60)
    private String delai;

    /** Officine propriétaire d'un produit créé par un pharmacien ; null pour le catalogue commun. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "officine_id")
    private Officine officine;

    @Column(length = 300)
    private String description;

    /** Produit retiré par son officine mais conservé pour l'historique des commandes. */
    @Column(name = "archive")
    private Boolean archive;

    @Column(name = "cree_le")
    private Instant creeLe;

    protected Medicament() { }

    /** Produit propre à une officine. */
    public static Medicament propre(Officine o, String nom, String categorie, String forme, boolean surOrdonnance,
                                    String description, int prix) {
        Medicament m = new Medicament(nom, categorie, prix, o.getNom(), true, surOrdonnance, forme, null);
        m.officine = o;
        m.description = description;
        m.archive = false;
        m.creeLe = Instant.now();
        return m;
    }

    public void maj(String nom, String categorie, String forme, boolean surOrdonnance, String description, int prix) {
        this.nom = nom;
        this.categorie = categorie;
        this.forme = forme;
        this.surOrdonnance = surOrdonnance;
        this.description = description;
        this.prix = prix;
    }

    public void setCategorie(String categorie) { this.categorie = categorie; }
    public void setArchive(boolean archive) { this.archive = archive; }

    public Officine getOfficine() { return officine; }
    public String getDescription() { return description; }
    public boolean estArchive() { return Boolean.TRUE.equals(archive); }
    public Instant getCreeLe() { return creeLe; }

    /** Visible de cette officine : catalogue commun ou produit qu'elle a créé. */
    public boolean visiblePour(Long officineId) { return officine == null || officine.getId().equals(officineId); }

    public Medicament(String nom, String categorie, int prix, String pharmacie,
                      boolean enStock, boolean surOrdonnance, String forme, String delai) {
        this.nom = nom;
        this.categorie = categorie;
        this.prix = prix;
        this.pharmacie = pharmacie;
        this.enStock = enStock;
        this.surOrdonnance = surOrdonnance;
        this.forme = forme;
        this.delai = delai;
    }

    public Long getId() { return id; }
    public String getNom() { return nom; }
    public String getCategorie() { return categorie; }
    public int getPrix() { return prix; }
    public String getPharmacie() { return pharmacie; }
    public boolean isEnStock() { return enStock; }
    public void setEnStock(boolean enStock) { this.enStock = enStock; }
    public boolean isSurOrdonnance() { return surOrdonnance; }
    public String getForme() { return forme; }
    public String getDelai() { return delai; }
}
