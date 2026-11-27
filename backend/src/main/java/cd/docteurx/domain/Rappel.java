package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Trace d'une action groupée envoyée aux patients (rappel, encouragement…). */
@Entity
@Table(name = "rappel")
public class Rappel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** medicaments, encouragement ou rendez_vous. */
    @Column(nullable = false, length = 30)
    private String type;

    @Column(nullable = false)
    private int destinataires;

    @ManyToOne
    @JoinColumn(name = "envoye_par_id")
    private Utilisateur envoyePar;

    @Column(name = "envoye_le", nullable = false)
    private Instant envoyeLe;

    protected Rappel() { }

    public Rappel(String type, int destinataires, Utilisateur envoyePar) {
        this.type = type;
        this.destinataires = destinataires;
        this.envoyePar = envoyePar;
    }

    @PrePersist
    void avantCreation() { if (envoyeLe == null) envoyeLe = Instant.now(); }

    public Long getId() { return id; }
    public String getType() { return type; }
    public int getDestinataires() { return destinataires; }
    public Instant getEnvoyeLe() { return envoyeLe; }
}
