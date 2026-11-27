package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Signalement d'urgence d'un patient. Il part d'abord aux opérateurs de régulation en garde,
 * puis à l'équipe médicale s'il n'est pas pris en charge à temps. Une ambulance n'est enregistrée
 * que lorsque l'opérateur l'a réellement engagée auprès d'un service d'ambulance.
 */
@Entity
@Table(name = "alerte_urgence", indexes = @Index(name = "idx_alerte_urgence_statut", columnList = "statut,cree_le"))
public class AlerteUrgence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Utilisateur patient;

    @Column(nullable = false, length = 80)
    private String situation;

    @Column(length = 1000)
    private String description;

    @Column(length = 30)
    private String telephone;

    /** Adresse ou point de repère saisi par le patient. */
    @Column(length = 300)
    private String adresse;

    private Double latitude;
    private Double longitude;

    /** urgence (page Urgence) ou pre_diagnostic (orientation « ambulance »). */
    @Column(nullable = false, length = 20)
    private String source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutUrgence statut = StatutUrgence.OUVERTE;

    @ManyToOne
    @JoinColumn(name = "pris_en_charge_par_id")
    private Utilisateur prisEnChargePar;

    @Column(name = "note_cloture", length = 500)
    private String noteCloture;

    /** Date à laquelle l'alerte, restée sans prise en charge, a été relayée à l'équipe médicale. */
    @Column(name = "relayee_le")
    private Instant relayeeLe;

    /* Ambulance engagée par l'opérateur, après confirmation du service d'ambulance. */
    /** engagee, sur_place, transport, arrivee, annulee — vide si aucune ambulance. */
    @Column(name = "ambulance_etape", length = 20)
    private String ambulanceEtape;

    @Column(name = "ambulance_service", length = 120)
    private String ambulanceService;

    @Column(name = "ambulance_vehicule", length = 80)
    private String ambulanceVehicule;

    @Column(name = "ambulance_telephone", length = 30)
    private String ambulanceTelephone;

    @Column(name = "ambulance_destination", length = 200)
    private String ambulanceDestination;

    @Column(name = "ambulance_maj_le")
    private Instant ambulanceMajLe;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "maj_le", nullable = false)
    private Instant majLe;

    protected AlerteUrgence() { }

    public AlerteUrgence(Utilisateur patient, String situation, String description, String telephone,
                         String adresse, Double latitude, Double longitude, String source) {
        this.patient = patient;
        this.situation = situation;
        this.description = description;
        this.telephone = telephone;
        this.adresse = adresse;
        this.latitude = latitude;
        this.longitude = longitude;
        this.source = source;
    }

    @PrePersist
    void avantCreation() {
        Instant maintenant = Instant.now();
        if (creeLe == null) creeLe = maintenant;
        majLe = maintenant;
    }

    public void prendreEnCharge(Utilisateur soignant) {
        this.statut = StatutUrgence.PRISE_EN_CHARGE;
        this.prisEnChargePar = soignant;
        this.majLe = Instant.now();
    }

    public void cloturer(String note) {
        this.statut = StatutUrgence.CLOTUREE;
        this.noteCloture = note;
        this.majLe = Instant.now();
    }

    public void toucher() { this.majLe = Instant.now(); }

    public void relayer() { this.relayeeLe = Instant.now(); }

    public void ambulance(String etape, String service, String vehicule, String telephone, String destination) {
        this.ambulanceEtape = etape;
        if (service != null) this.ambulanceService = service;
        if (vehicule != null) this.ambulanceVehicule = vehicule;
        if (telephone != null) this.ambulanceTelephone = telephone;
        if (destination != null) this.ambulanceDestination = destination;
        this.ambulanceMajLe = Instant.now();
        this.majLe = this.ambulanceMajLe;
    }

    public Instant getRelayeeLe() { return relayeeLe; }
    public String getAmbulanceEtape() { return ambulanceEtape; }
    public String getAmbulanceService() { return ambulanceService; }
    public String getAmbulanceVehicule() { return ambulanceVehicule; }
    public String getAmbulanceTelephone() { return ambulanceTelephone; }
    public String getAmbulanceDestination() { return ambulanceDestination; }
    public Instant getAmbulanceMajLe() { return ambulanceMajLe; }

    public Long getId() { return id; }
    public Utilisateur getPatient() { return patient; }
    public String getSituation() { return situation; }
    public String getDescription() { return description; }
    public String getTelephone() { return telephone; }
    public String getAdresse() { return adresse; }
    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public String getSource() { return source; }
    public StatutUrgence getStatut() { return statut; }
    public Utilisateur getPrisEnChargePar() { return prisEnChargePar; }
    public String getNoteCloture() { return noteCloture; }
    public Instant getCreeLe() { return creeLe; }
    public Instant getMajLe() { return majLe; }
}
