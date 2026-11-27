package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Paiement d'une commande. Mobile Money : demande envoyée sur le téléphone du patient par l'agrégateur,
 * confirmée par une vérification auprès de l'agrégateur (jamais sur la seule foi d'un rappel).
 */
@Entity
@Table(name = "paiement", indexes = @Index(name = "idx_paiement_statut", columnList = "statut,cree_le"))
public class Paiement {

    public enum Statut { EN_ATTENTE, REUSSI, ECHOUE, A_REMBOURSER, REMBOURSE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "commande_id", nullable = false)
    private Commande commande;

    /** Montant en francs congolais. */
    @Column(nullable = false)
    private int montant;

    @Column(nullable = false, length = 3)
    private String devise = "CDF";

    /** mpesa, orange, airtel, afrimoney. */
    @Column(nullable = false, length = 20)
    private String operateur;

    @Column(nullable = false, length = 20)
    private String telephone;

    /** Agrégateur utilisé (test, flexpay…). */
    @Column(nullable = false, length = 20)
    private String fournisseur;

    /** Notre référence, transmise à l'agrégateur. */
    @Column(nullable = false, unique = true, length = 40)
    private String reference;

    /** Référence de l'agrégateur (numéro de commande). */
    @Column(name = "reference_fournisseur", length = 80)
    private String referenceFournisseur;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Statut statut = Statut.EN_ATTENTE;

    @Column(length = 300)
    private String message;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "maj_le", nullable = false)
    private Instant majLe;

    protected Paiement() { }

    public Paiement(Commande commande, int montant, String operateur, String telephone, String fournisseur, String reference) {
        this.commande = commande;
        this.montant = montant;
        this.operateur = operateur;
        this.telephone = telephone;
        this.fournisseur = fournisseur;
        this.reference = reference;
        this.creeLe = Instant.now();
        this.majLe = creeLe;
    }

    public void finir(Statut s, String message) { this.statut = s; this.message = message; this.majLe = Instant.now(); }
    public void setReferenceFournisseur(String r) { this.referenceFournisseur = r; this.majLe = Instant.now(); }

    public Long getId() { return id; }
    public Commande getCommande() { return commande; }
    public int getMontant() { return montant; }
    public String getDevise() { return devise; }
    public String getOperateur() { return operateur; }
    public String getTelephone() { return telephone; }
    public String getFournisseur() { return fournisseur; }
    public String getReference() { return reference; }
    public String getReferenceFournisseur() { return referenceFournisseur; }
    public Statut getStatut() { return statut; }
    public String getMessage() { return message; }
    public Instant getCreeLe() { return creeLe; }
    public Instant getMajLe() { return majLe; }
}
