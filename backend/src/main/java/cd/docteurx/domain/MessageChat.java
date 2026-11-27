package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "message_chat", indexes = {
        @Index(name = "idx_message_chat_conversation_date", columnList = "conversation_id,cree_le")
})
public class MessageChat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @ManyToOne(optional = false)
    @JoinColumn(name = "expediteur_id", nullable = false)
    private Utilisateur expediteur;

    @Column(nullable = false, length = 4000)
    private String contenu;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    /** texte (par défaut) ou appel : ligne de journal « Appel vidéo · 3 min 05 s ». */
    @Column(length = 10)
    private String genre;

    /** Pièce jointe (image ou PDF) : métadonnées ici, contenu dans fichier_message. */
    @Column(name = "fichier_nom", length = 120)
    private String fichierNom;

    @Column(name = "fichier_type", length = 40)
    private String fichierType;

    @Column(name = "fichier_taille")
    private Integer fichierTaille;

    /** Lu par le destinataire. */
    @Column(name = "lu_le")
    private Instant luLe;

    protected MessageChat() { }

    public MessageChat(Conversation conversation, Utilisateur expediteur, String contenu) {
        this.conversation = conversation;
        this.expediteur = expediteur;
        this.contenu = contenu;
    }

    @PrePersist
    void avantCreation() { if (creeLe == null) creeLe = Instant.now(); }

    public Long getId() { return id; }
    public Conversation getConversation() { return conversation; }
    public Utilisateur getExpediteur() { return expediteur; }
    public String getContenu() { return contenu; }
    public Instant getCreeLe() { return creeLe; }
    public Instant getLuLe() { return luLe; }
    public String getGenre() { return genre == null ? "texte" : genre; }
    public void setGenre(String genre) { this.genre = genre; }
    public void joindre(String nom, String type, int taille) {
        this.fichierNom = nom; this.fichierType = type; this.fichierTaille = taille; this.genre = "fichier";
    }
    public String getFichierNom() { return fichierNom; }
    public String getFichierType() { return fichierType; }
    public Integer getFichierTaille() { return fichierTaille; }
}
