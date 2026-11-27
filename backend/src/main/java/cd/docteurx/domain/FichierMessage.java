package cd.docteurx.domain;

import jakarta.persistence.*;

/** Contenu d'une pièce jointe de téléconsultation (photo d'une lésion, d'une dent, résultat d'analyse en PDF…). */
@Entity
@Table(name = "fichier_message")
public class FichierMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "message_id", nullable = false, unique = true)
    private MessageChat message;

    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] donnees;

    protected FichierMessage() { }

    public FichierMessage(MessageChat message, byte[] donnees) {
        this.message = message;
        this.donnees = donnees;
    }

    public Long getId() { return id; }
    public MessageChat getMessage() { return message; }
    public byte[] getDonnees() { return donnees; }
}
