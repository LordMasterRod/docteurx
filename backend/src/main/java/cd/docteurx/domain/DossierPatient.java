package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Dossier de suivi visible dans le tableau de bord administrateur. */
@Entity
@Table(name = "dossier_patient")
public class DossierPatient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Référence lisible, ex. DX-001. */
    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 120)
    private String nom;

    private Integer age;

    @Column(length = 120)
    private String diagnostic;

    @Column(length = 60)
    private String statut;

    /** Couleur du badge : green, blue, violet, amber, red, gray. */
    @Column(length = 20)
    private String ton;

    @OneToOne
    @JoinColumn(name = "utilisateur_id", unique = true)
    private Utilisateur utilisateur;

    @Column(name = "derniere_activite")
    private Instant derniereActivite;

    protected DossierPatient() { }

    public DossierPatient(String code, String nom, Integer age, String diagnostic,
                          String statut, String ton, Instant derniereActivite) {
        this.code = code;
        this.nom = nom;
        this.age = age;
        this.diagnostic = diagnostic;
        this.statut = statut;
        this.ton = ton;
        this.derniereActivite = derniereActivite;
    }

    public void majSuivi(String diagnostic, String statut, String ton) {
        if (diagnostic != null) this.diagnostic = diagnostic;
        this.statut = statut;
        this.ton = ton;
        this.derniereActivite = Instant.now();
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getNom() { return nom; }
    public Integer getAge() { return age; }
    public String getDiagnostic() { return diagnostic; }
    public String getStatut() { return statut; }
    public String getTon() { return ton; }
    public Utilisateur getUtilisateur() { return utilisateur; }
    public void setUtilisateur(Utilisateur utilisateur) { this.utilisateur = utilisateur; }
    public Instant getDerniereActivite() { return derniereActivite; }
}
