package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "notification", indexes = {
        @Index(name = "idx_notification_destinataire_date", columnList = "destinataire_id,cree_le"),
        @Index(name = "idx_notification_destinataire_lue", columnList = "destinataire_id,lue_le")
})
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "destinataire_id", nullable = false)
    private Utilisateur destinataire;

    @Column(nullable = false, length = 30)
    private String type;

    @Column(nullable = false, length = 120)
    private String titre;

    @Column(nullable = false, length = 500)
    private String contenu;

    @Column(length = 255)
    private String lien;

    @Column(name = "reference_id")
    private Long referenceId;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "lue_le")
    private Instant lueLe;

    /** Nombre d'événements regroupés dans cette notification (ex. 3 messages non lus). */
    private Integer compteur;

    /** Envoi par e-mail traité (envoyé, ou écarté : préférence, adresse de démonstration…). */
    @Column(name = "email_traite_le")
    private Instant emailTraiteLe;

    /** Vrai si l'e-mail a réellement été envoyé. */
    @Column(name = "email_envoye")
    private Boolean emailEnvoye;

    protected Notification() { }

    public Notification(Utilisateur destinataire, String type, String titre, String contenu,
                       String lien, Long referenceId) {
        this.destinataire = destinataire;
        this.type = type;
        this.titre = titre;
        this.contenu = contenu;
        this.lien = lien;
        this.referenceId = referenceId;
    }

    @PrePersist
    void avantCreation() { if (creeLe == null) creeLe = Instant.now(); }

    public void marquerLue() { if (lueLe == null) lueLe = Instant.now(); }

    /** Nombre d'événements regroupés (repris d'une notification précédente non lue). */
    public void setCompteur(int compteur) { this.compteur = compteur; }

    public int getCompteur() { return compteur == null ? 1 : compteur; }

    public Instant getEmailTraiteLe() { return emailTraiteLe; }
    public boolean isEmailEnvoye() { return Boolean.TRUE.equals(emailEnvoye); }
    /** Reprend l'état d'envoi d'une notification regroupée : un seul e-mail par rafale de messages non lus. */
    public void reprendreEmail(Notification precedente) {
        this.emailTraiteLe = precedente.emailTraiteLe;
        this.emailEnvoye = precedente.emailEnvoye;
    }
    public void emailTraite(boolean envoye) {
        this.emailTraiteLe = Instant.now();
        this.emailEnvoye = envoye;
    }

    public Long getId() { return id; }
    public Utilisateur getDestinataire() { return destinataire; }
    public String getType() { return type; }
    public String getTitre() { return titre; }
    public String getContenu() { return contenu; }
    public String getLien() { return lien; }
    public Long getReferenceId() { return referenceId; }
    public Instant getCreeLe() { return creeLe; }
    public Instant getLueLe() { return lueLe; }
}
