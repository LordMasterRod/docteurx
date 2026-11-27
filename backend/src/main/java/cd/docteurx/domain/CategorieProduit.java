package cd.docteurx.domain;

import java.time.Instant;

import jakarta.persistence.*;

/** Catégorie créée par un pharmacien pour ranger ses propres produits (en plus de celles du catalogue commun). */
@Entity
@Table(name = "categorie_produit",
        uniqueConstraints = @UniqueConstraint(name = "uk_categorie_officine", columnNames = {"officine_id", "nom"}))
public class CategorieProduit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "officine_id", nullable = false)
    private Officine officine;

    @Column(nullable = false, length = 60)
    private String nom;

    @Column(length = 200)
    private String description;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected CategorieProduit() { }

    public CategorieProduit(Officine officine, String nom, String description) {
        this.officine = officine;
        this.nom = nom;
        this.description = description;
        this.creeLe = Instant.now();
    }

    public void maj(String nom, String description) {
        this.nom = nom;
        this.description = description;
    }

    public Long getId() { return id; }
    public Officine getOfficine() { return officine; }
    public String getNom() { return nom; }
    public String getDescription() { return description; }
    public Instant getCreeLe() { return creeLe; }
}
