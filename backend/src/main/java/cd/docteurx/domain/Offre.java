package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Prix et stock d'un médicament dans une officine, tenus par le pharmacien. */
@Entity
@Table(name = "offre", uniqueConstraints = @UniqueConstraint(name = "uk_offre", columnNames = {"officine_id", "medicament_id"}))
public class Offre {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "officine_id", nullable = false)
    private Officine officine;

    @ManyToOne(optional = false)
    @JoinColumn(name = "medicament_id", nullable = false)
    private Medicament medicament;

    /** Prix en francs congolais. */
    @Column(nullable = false)
    private int prix;

    /** Unités disponibles (0 = rupture). */
    @Column(nullable = false)
    private int stock;

    /** Délai de réapprovisionnement annoncé en cas de rupture. */
    @Column(length = 60)
    private String delai;

    /**
     * Spécialité étrangère, non disponible au pays : le pharmacien la fait venir sur commande.
     * Commandable même sans stock, livrée sous {@code delaiImportJours} jours.
     */
    @Column(name = "importation")
    private Boolean importation;

    @Column(name = "delai_import_jours")
    private Integer delaiImportJours;

    @Column(name = "maj_le", nullable = false)
    private Instant majLe;

    protected Offre() { }

    public Offre(Officine officine, Medicament medicament, int prix, int stock) {
        this.officine = officine;
        this.medicament = medicament;
        this.prix = prix;
        this.stock = stock;
        this.majLe = Instant.now();
    }

    public void maj(int prix, int stock, String delai) {
        this.prix = prix;
        this.stock = stock;
        this.delai = delai;
        this.majLe = Instant.now();
    }

    public void importation(Integer jours) {
        this.importation = jours != null && jours > 0;
        this.delaiImportJours = Boolean.TRUE.equals(importation) ? jours : null;
        this.majLe = Instant.now();
    }
    public boolean estImportation() { return Boolean.TRUE.equals(importation); }
    public Integer getDelaiImportJours() { return delaiImportJours; }
    /** En stock, ou commandable sur importation. */
    public boolean peutServir(int quantite) { return stock >= quantite || estImportation(); }

    public void retirer(int n) { this.stock = Math.max(0, stock - n); this.majLe = Instant.now(); }
    public void remettre(int n) { this.stock += n; this.majLe = Instant.now(); }

    public Long getId() { return id; }
    public Officine getOfficine() { return officine; }
    public Medicament getMedicament() { return medicament; }
    public int getPrix() { return prix; }
    public int getStock() { return stock; }
    public String getDelai() { return delai; }
    public Instant getMajLe() { return majLe; }
}
