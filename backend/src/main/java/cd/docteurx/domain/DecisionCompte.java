package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Journal des décisions sur un compte professionnel. Les lignes ne sont jamais modifiées. */
@Entity
@Table(name = "decision_compte", indexes = @Index(name = "idx_decision_compte_utilisateur", columnList = "utilisateur_id,cree_le"))
public class DecisionCompte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;

    /** soumission, approbation, refus, suspension, reactivation, modification_ordre */
    @Column(nullable = false, length = 30)
    private String action;

    /** Administrateur auteur de la décision (vide pour une soumission par le médecin). */
    @ManyToOne
    @JoinColumn(name = "auteur_id")
    private Utilisateur auteur;

    @Column(length = 500)
    private String motif;

    /** Numéro d'Ordre au moment de l'action. */
    @Column(name = "numero_ordre", length = 40)
    private String numeroOrdre;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected DecisionCompte() { }

    public DecisionCompte(Utilisateur utilisateur, String action, Utilisateur auteur, String motif) {
        this.utilisateur = utilisateur;
        this.action = action;
        this.auteur = auteur;
        this.motif = motif;
        this.numeroOrdre = utilisateur.getNumeroOrdre();
    }

    @PrePersist
    void avantCreation() { if (creeLe == null) creeLe = Instant.now(); }

    public Long getId() { return id; }
    public Utilisateur getUtilisateur() { return utilisateur; }
    public String getAction() { return action; }
    public Utilisateur getAuteur() { return auteur; }
    public String getMotif() { return motif; }
    public String getNumeroOrdre() { return numeroOrdre; }
    public Instant getCreeLe() { return creeLe; }
}
