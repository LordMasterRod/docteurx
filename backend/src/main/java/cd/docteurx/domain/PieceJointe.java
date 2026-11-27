package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Photo jointe par le patient à son pré-diagnostic (lésion, éruption, document…). */
@Entity
@Table(name = "piece_jointe", indexes = @Index(name = "idx_piece_jointe_ordonnance", columnList = "ordonnance_id"))
public class PieceJointe {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "ordonnance_id", nullable = false)
    private Ordonnance ordonnance;

    @Column(name = "type_mime", nullable = false, length = 40)
    private String typeMime;

    @Column(nullable = false)
    private int taille;

    /** Contenu de l'image (bytea sous PostgreSQL). */
    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] donnees;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    protected PieceJointe() { }

    public PieceJointe(Ordonnance ordonnance, String typeMime, byte[] donnees) {
        this.ordonnance = ordonnance;
        this.typeMime = typeMime;
        this.donnees = donnees;
        this.taille = donnees.length;
    }

    @PrePersist
    void avantCreation() { if (creeLe == null) creeLe = Instant.now(); }

    public Long getId() { return id; }
    public Ordonnance getOrdonnance() { return ordonnance; }
    public String getTypeMime() { return typeMime; }
    public int getTaille() { return taille; }
    public byte[] getDonnees() { return donnees; }
    public Instant getCreeLe() { return creeLe; }
}
