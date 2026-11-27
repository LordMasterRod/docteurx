package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Dossier issu du pré-diagnostic : motif, réponses, ordonnance préliminaire.
 * Il est relu dans le forum médecins puis validé ou ajusté.
 */
@Entity
@Table(name = "ordonnance")
public class Ordonnance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Compte du patient (absent pour les dossiers de démonstration anonymisés). */
    @ManyToOne
    @JoinColumn(name = "patient_id")
    private Utilisateur patient;

    /** Nom affiché dans le forum (« Didier Muamba » ou « Patient DX-001 »). */
    @Column(name = "patient_nom", nullable = false, length = 120)
    private String patientNom;

    @Column(nullable = false, length = 80)
    private String specialite;

    @Column(nullable = false, length = 300)
    private String motif;

    @Column(length = 60)
    private String fievre;

    @Column(length = 2000)
    private String observations;

    /** Orientation proposée : ordonnance, teleconsultation ou ambulance. */
    @Column(length = 30)
    private String orientation;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "ordonnance_medicament", joinColumns = @JoinColumn(name = "ordonnance_id"))
    @OrderColumn(name = "position")
    @Column(name = "libelle", length = 160)
    private List<String> medicaments = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutOrdonnance statut = StatutOrdonnance.EN_ATTENTE;

    @Column(name = "note_medecin", length = 1000)
    private String noteMedecin;

    /** Médecin qui a validé ou ajusté l'ordonnance. */
    @ManyToOne
    @JoinColumn(name = "medecin_id")
    private Utilisateur medecin;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "traitee_le")
    private Instant traiteeLe;

    /** Code que le pharmacien saisit (ou scanne) pour vérifier l'authenticité de l'ordonnance. */
    @Column(name = "code_verification", unique = true, length = 12)
    private String codeVerification;

    /** Délivrance en pharmacie : une ordonnance n'est servie qu'une fois. */
    @Column(name = "delivree_le")
    private Instant delivreeLe;

    @ManyToOne
    @JoinColumn(name = "delivree_par_id")
    private Officine delivreePar;

    protected Ordonnance() { }

    /** Âge et sexe du patient au moment de la demande (recopiés : l'ordonnance reste juste même si le profil change). */
    @Column(name = "patient_naissance")
    private java.time.LocalDate patientNaissance;

    @Column(name = "patient_sexe", length = 1)
    private String patientSexe;

    public Ordonnance(Utilisateur patient, String patientNom, String specialite, String motif) {
        this.patient = patient;
        this.patientNom = patientNom;
        this.patientNaissance = patient == null ? null : patient.getDateNaissance();
        this.patientSexe = patient == null ? null : patient.getSexe();
        this.specialite = specialite;
        this.motif = motif;
    }

    @PrePersist
    void avantCreation() { if (creeLe == null) creeLe = Instant.now(); }

    /** Décision du médecin. */
    public void traiter(StatutOrdonnance nouveauStatut, Utilisateur parMedecin) {
        this.statut = nouveauStatut;
        this.medecin = parMedecin;
        this.traiteeLe = Instant.now();
    }

    public Long getId() { return id; }
    public Utilisateur getPatient() { return patient; }
    public String getPatientNom() { return patientNom; }
    public java.time.LocalDate getPatientNaissance() { return patientNaissance; }
    public String getPatientSexe() { return patientSexe; }

    /** « 34 ans », « 18 mois » (moins de 2 ans), « 3 semaines »… à la date de la demande. */
    public String getPatientAge() {
        if (patientNaissance == null) return null;
        java.time.LocalDate ref = creeLe == null ? java.time.LocalDate.now()
                : java.time.LocalDate.ofInstant(creeLe, java.time.ZoneId.of("Africa/Kinshasa"));
        java.time.Period p = java.time.Period.between(patientNaissance, ref);
        if (p.getYears() >= 2) return p.getYears() + " ans";
        long mois = p.toTotalMonths();
        if (mois >= 1) return mois + " mois";
        long jours = java.time.temporal.ChronoUnit.DAYS.between(patientNaissance, ref);
        return jours >= 7 ? (jours / 7) + " semaine" + (jours >= 14 ? "s" : "") : Math.max(jours, 0) + " jour" + (jours > 1 ? "s" : "");
    }
    public String getSpecialite() { return specialite; }
    public String getMotif() { return motif; }
    public String getFievre() { return fievre; }
    public void setFievre(String fievre) { this.fievre = fievre; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
    public String getOrientation() { return orientation; }
    public void setOrientation(String orientation) { this.orientation = orientation; }
    public List<String> getMedicaments() { return medicaments; }
    public void setMedicaments(List<String> medicaments) {
        this.medicaments.clear();
        if (medicaments != null) this.medicaments.addAll(medicaments);
    }
    public StatutOrdonnance getStatut() { return statut; }
    public void setStatut(StatutOrdonnance statut) { this.statut = statut; }
    public String getNoteMedecin() { return noteMedecin; }
    public void setNoteMedecin(String noteMedecin) { this.noteMedecin = noteMedecin; }
    public Utilisateur getMedecin() { return medecin; }
    public Instant getCreeLe() { return creeLe; }
    public void setCreeLe(Instant creeLe) { this.creeLe = creeLe; }
    public Instant getTraiteeLe() { return traiteeLe; }
    public String getCodeVerification() { return codeVerification; }
    public void setCodeVerification(String code) { this.codeVerification = code; }
    public Instant getDelivreeLe() { return delivreeLe; }
    public Officine getDelivreePar() { return delivreePar; }
    public void delivrer(Officine o) { this.delivreeLe = Instant.now(); this.delivreePar = o; }
    public void annulerDelivrance() { this.delivreeLe = null; this.delivreePar = null; }
    /** Valable en pharmacie : validée ou ajustée par un médecin, pas encore délivrée. */
    public boolean valablePourDelivrance() {
        return (statut == StatutOrdonnance.VALIDEE || statut == StatutOrdonnance.MODIFIEE) && delivreeLe == null;
    }
}
