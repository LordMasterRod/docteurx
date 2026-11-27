package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;

/**
 * Appel audio ou vidéo entre les deux participants d'une conversation de téléconsultation,
 * ou entre un patient et l'équipe d'urgence à propos d'une alerte.
 * Le média passe en direct entre les navigateurs (WebRTC) ; le serveur relaie la signalisation
 * et garde la trace de l'appel.
 */
@Entity
@Table(name = "appel", indexes = {
        @Index(name = "idx_appel_statut", columnList = "statut,cree_le"),
        @Index(name = "idx_appel_conversation", columnList = "conversation_id"),
        @Index(name = "idx_appel_alerte", columnList = "alerte_id")
})
public class Appel {

    public enum Statut { SONNERIE, EN_COURS, TERMINE, MANQUE, REFUSE, ANNULE, ECHEC }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Conversation de téléconsultation (vide pour un appel d'urgence). */
    @ManyToOne
    @JoinColumn(name = "conversation_id")
    private Conversation conversation;

    /** Alerte d'urgence (vide pour un appel de téléconsultation). */
    @ManyToOne
    @JoinColumn(name = "alerte_id")
    private AlerteUrgence alerte;

    @ManyToOne(optional = false)
    @JoinColumn(name = "appelant_id", nullable = false)
    private Utilisateur appelant;

    @ManyToOne(optional = false)
    @JoinColumn(name = "appele_id", nullable = false)
    private Utilisateur appele;

    /** audio ou video */
    @Column(nullable = false, length = 10)
    private String type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Statut statut = Statut.SONNERIE;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "decroche_le")
    private Instant decrocheLe;

    @Column(name = "termine_le")
    private Instant termineLe;

    protected Appel() { }

    public Appel(Conversation conversation, Utilisateur appelant, Utilisateur appele, String type) {
        this(conversation, null, appelant, appele, type);
    }

    public Appel(Conversation conversation, AlerteUrgence alerte, Utilisateur appelant, Utilisateur appele, String type) {
        this.conversation = conversation;
        this.alerte = alerte;
        this.appelant = appelant;
        this.appele = appele;
        this.type = type;
    }

    @PrePersist
    void avantCreation() { if (creeLe == null) creeLe = Instant.now(); }

    public void decrocher() { statut = Statut.EN_COURS; decrocheLe = Instant.now(); }

    public void terminer(Statut fin) { statut = fin; termineLe = Instant.now(); }

    public boolean actif() { return statut == Statut.SONNERIE || statut == Statut.EN_COURS; }

    /** Durée de la communication en secondes (0 si jamais décroché). */
    public long dureeSecondes() {
        if (decrocheLe == null) return 0;
        return Duration.between(decrocheLe, termineLe == null ? Instant.now() : termineLe).getSeconds();
    }

    public boolean participe(Utilisateur u) {
        return appelant.getId().equals(u.getId()) || appele.getId().equals(u.getId());
    }

    public Utilisateur autre(Utilisateur u) { return appelant.getId().equals(u.getId()) ? appele : appelant; }

    public Long getId() { return id; }
    public Conversation getConversation() { return conversation; }
    public AlerteUrgence getAlerte() { return alerte; }
    public Utilisateur getAppelant() { return appelant; }
    public Utilisateur getAppele() { return appele; }
    public String getType() { return type; }
    public Statut getStatut() { return statut; }
    public Instant getCreeLe() { return creeLe; }
    public Instant getDecrocheLe() { return decrocheLe; }
    public Instant getTermineLe() { return termineLe; }
}
