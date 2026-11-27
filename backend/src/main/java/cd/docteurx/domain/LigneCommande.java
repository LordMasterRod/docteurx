package cd.docteurx.domain;

import jakarta.persistence.*;

/** Ligne d'une commande : un médicament, une quantité, le prix au moment de l'achat. */
@Entity
@Table(name = "ligne_commande")
public class LigneCommande {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "commande_id")
    private Commande commande;

    @ManyToOne(optional = false)
    @JoinColumn(name = "medicament_id")
    private Medicament medicament;

    @Column(nullable = false)
    private int quantite;

    @Column(name = "prix_unitaire", nullable = false)
    private int prixUnitaire;

    /** Spécialité étrangère commandée sur importation (pas prise sur le stock) : délai en jours. */
    @Column(name = "import_jours")
    private Integer importJours;

    protected LigneCommande() { }

    LigneCommande(Commande commande, Medicament medicament, int quantite, int prixUnitaire) {
        this.commande = commande;
        this.medicament = medicament;
        this.quantite = quantite;
        this.prixUnitaire = prixUnitaire;
    }

    public Long getId() { return id; }
    public Medicament getMedicament() { return medicament; }
    public int getQuantite() { return quantite; }
    public int getPrixUnitaire() { return prixUnitaire; }
    public Integer getImportJours() { return importJours; }
    public boolean estImportee() { return importJours != null; }
    void setImportJours(Integer j) { this.importJours = j; }
}
