package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "conversation",
        uniqueConstraints = @UniqueConstraint(name = "uk_conversation_patient_medecin",
                columnNames = {"patient_id", "medecin_id"}))
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Utilisateur patient;

    @ManyToOne(optional = false)
    @JoinColumn(name = "medecin_id", nullable = false)
    private Utilisateur medecin;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "derniere_activite", nullable = false)
    private Instant derniereActivite;

    protected Conversation() { }

    public Conversation(Utilisateur patient, Utilisateur medecin) {
        this.patient = patient;
        this.medecin = medecin;
    }

    @PrePersist
    void avantCreation() {
        Instant maintenant = Instant.now();
        if (creeLe == null) creeLe = maintenant;
        if (derniereActivite == null) derniereActivite = maintenant;
    }

    public void actualiserActivite(Instant instant) { derniereActivite = instant; }

    public Long getId() { return id; }
    public Utilisateur getPatient() { return patient; }
    public Utilisateur getMedecin() { return medecin; }
    public Instant getCreeLe() { return creeLe; }
    public Instant getDerniereActivite() { return derniereActivite; }
}
