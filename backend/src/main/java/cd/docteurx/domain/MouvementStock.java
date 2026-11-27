package cd.docteurx.domain;

import java.time.Instant;

import jakarta.persistence.*;

/**
 * Historique du stock d'une officine : chaque entrée, sortie, inventaire, vente ou retour est tracé
 * avec la quantité, le stock obtenu, le motif et son auteur. Jamais modifié ni supprimé.
 */
@Entity
@Table(name = "mouvement_stock", indexes = {
        @Index(name = "ix_mouvement_officine", columnList = "officine_id, id"),
        @Index(name = "ix_mouvement_produit", columnList = "officine_id, medicament_id, id")})
public class MouvementStock {

    /** Types de mouvement (valeur échangée avec le frontend). */
    public static final String ENTREE = "entree", SORTIE = "sortie", INVENTAIRE = "inventaire",
            VENTE = "vente", RETOUR = "retour", REFERENCEMENT = "referencement";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "officine_id", nullable = false)
    private Officine officine;

    @ManyToOne(optional = false)
    @JoinColumn(name = "medicament_id", nullable = false)
    private Medicament medicament;

    @Column(nullable = false, length = 20)
    private String type;

    /** Variation du stock (positive ou négative). */
    @Column(nullable = false)
    private int quantite;

    @Column(name = "stock_apres", nullable = false)
    private int stockApres;

    @Column(length = 200)
    private String motif;

    @Column(name = "auteur_id")
    private Long auteurId;

    @Column(name = "auteur_nom", length = 120)
    private String auteurNom;

    @Column(name = "commande_id")
    private Long commandeId;

    @Column(nullable = false)
    private Instant quand;

    protected MouvementStock() { }

    public MouvementStock(Officine officine, Medicament medicament, String type, int quantite, int stockApres,
                          String motif, Utilisateur auteur, Long commandeId) {
        this.officine = officine;
        this.medicament = medicament;
        this.type = type;
        this.quantite = quantite;
        this.stockApres = stockApres;
        this.motif = motif;
        this.auteurId = auteur == null ? null : auteur.getId();
        this.auteurNom = auteur == null ? null : auteur.getNom();
        this.commandeId = commandeId;
        this.quand = Instant.now();
    }

    public Long getId() { return id; }
    public Officine getOfficine() { return officine; }
    public Medicament getMedicament() { return medicament; }
    public String getType() { return type; }
    public int getQuantite() { return quantite; }
    public int getStockApres() { return stockApres; }
    public String getMotif() { return motif; }
    public Long getAuteurId() { return auteurId; }
    public String getAuteurNom() { return auteurNom; }
    public Long getCommandeId() { return commandeId; }
    public Instant getQuand() { return quand; }
}
