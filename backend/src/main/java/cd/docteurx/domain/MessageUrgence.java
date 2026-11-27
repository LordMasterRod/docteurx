package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Message échangé sur une alerte d'urgence entre le patient et l'équipe médicale. */
@Entity
@Table(name = "message_urgence", indexes = @Index(name = "idx_message_urgence_alerte", columnList = "alerte_id,cree_le"))
public class MessageUrgence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "alerte_id", nullable = false)
    private AlerteUrgence alerte;

    /** Vide pour un message du système (prise en charge, clôture). */
    @ManyToOne
    @JoinColumn(name = "expediteur_id")
    private Utilisateur expediteur;

    @Column(nullable = false, length = 2000)
    private String contenu;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected MessageUrgence() { }

    public MessageUrgence(AlerteUrgence alerte, Utilisateur expediteur, String contenu) {
        this.alerte = alerte;
        this.expediteur = expediteur;
        this.contenu = contenu;
    }

    @PrePersist
    void avantCreation() { if (creeLe == null) creeLe = Instant.now(); }

    public Long getId() { return id; }
    public AlerteUrgence getAlerte() { return alerte; }
    public Utilisateur getExpediteur() { return expediteur; }
    public String getContenu() { return contenu; }
    public Instant getCreeLe() { return creeLe; }
}
