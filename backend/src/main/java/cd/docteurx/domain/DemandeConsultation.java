package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Demande de consultation d'un patient : il ne choisit pas son médecin.
 * Les médecins disponibles (de la spécialité demandée) sont prévenus ; le premier qui accepte
 * obtient la conversation, les autres ne peuvent plus la prendre.
 */
@Entity
@Table(name = "demande_consultation", indexes = {
        @Index(name = "idx_demande_statut", columnList = "statut,cree_le"),
        @Index(name = "idx_demande_patient", columnList = "patient_id,cree_le")
})
public class DemandeConsultation {

    public static final String EN_ATTENTE = "en_attente";
    public static final String ACCEPTEE = "acceptee";
    public static final String ANNULEE = "annulee";
    public static final String EXPIREE = "expiree";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Utilisateur patient;

    /** Spécialité souhaitée ; null = n'importe quel médecin. */
    @Column(length = 60)
    private String specialite;

    @Column(nullable = false, length = 1000)
    private String motif;

    /** Pré-diagnostic (ordonnance en attente) joint à la demande, s'il y en a un. */
    @Column(name = "ordonnance_id")
    private Long ordonnanceId;

    @Column(nullable = false, length = 20)
    private String statut = EN_ATTENTE;

    /** Médecin qui a accepté la demande. */
    @ManyToOne
    @JoinColumn(name = "medecin_id")
    private Utilisateur medecin;

    @ManyToOne
    @JoinColumn(name = "conversation_id")
    private Conversation conversation;

    /** Nombre de médecins prévenus à la création. */
    @Column(name = "medecins_prevenus")
    private Integer medecinsPrevenus;

    /** Vrai si au moins un médecin prévenu était en ligne et disponible. */
    @Column(name = "medecins_en_ligne")
    private Boolean medecinsEnLigne;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "prise_le")
    private Instant priseLe;

    @Column(name = "close_le")
    private Instant closeLe;

    protected DemandeConsultation() { }

    public DemandeConsultation(Utilisateur patient, String specialite, String motif, Long ordonnanceId) {
        this.patient = patient;
        this.specialite = specialite;
        this.motif = motif;
        this.ordonnanceId = ordonnanceId;
    }

    @PrePersist
    void avantCreation() { if (creeLe == null) creeLe = Instant.now(); }

    public void prevenus(int nombre, boolean enLigne) {
        this.medecinsPrevenus = nombre;
        this.medecinsEnLigne = enLigne;
    }

    public void lier(Conversation conversation) { this.conversation = conversation; }

    public void clore(String statut) {
        this.statut = statut;
        this.closeLe = Instant.now();
    }

    public boolean enAttente() { return EN_ATTENTE.equals(statut); }

    public Long getId() { return id; }
    public Utilisateur getPatient() { return patient; }
    public String getSpecialite() { return specialite; }
    public String getMotif() { return motif; }
    public Long getOrdonnanceId() { return ordonnanceId; }
    public String getStatut() { return statut; }
    public Utilisateur getMedecin() { return medecin; }
    public Conversation getConversation() { return conversation; }
    public int getMedecinsPrevenus() { return medecinsPrevenus == null ? 0 : medecinsPrevenus; }
    public boolean isMedecinsEnLigne() { return Boolean.TRUE.equals(medecinsEnLigne); }
    public Instant getCreeLe() { return creeLe; }
    public Instant getPriseLe() { return priseLe; }
    public Instant getCloseLe() { return closeLe; }
}
