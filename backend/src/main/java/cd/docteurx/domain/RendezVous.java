package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDateTime;

/** Rendez-vous programmé depuis le tableau de bord. */
@Entity
@Table(name = "rendez_vous")
public class RendezVous {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "dossier_id")
    private DossierPatient dossier;

    @Column(name = "date_heure", nullable = false)
    private LocalDateTime dateHeure;

    @Column(nullable = false, length = 60)
    private String type;

    @ManyToOne
    @JoinColumn(name = "cree_par_id")
    private Utilisateur creePar;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected RendezVous() { }

    public RendezVous(DossierPatient dossier, LocalDateTime dateHeure, String type, Utilisateur creePar) {
        this.dossier = dossier;
        this.dateHeure = dateHeure;
        this.type = type;
        this.creePar = creePar;
    }

    @PrePersist
    void avantCreation() { if (creeLe == null) creeLe = Instant.now(); }

    public Long getId() { return id; }
    public DossierPatient getDossier() { return dossier; }
    public LocalDateTime getDateHeure() { return dateHeure; }
    public String getType() { return type; }
    public Utilisateur getCreePar() { return creePar; }
    public Instant getCreeLe() { return creeLe; }
}
