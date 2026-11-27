package cd.docteurx.domain;

import jakarta.persistence.*;

/** Fiche d'un médecin proposé en téléconsultation. */
@Entity
@Table(name = "medecin")
public class Medecin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nom;

    @Column(nullable = false, length = 80)
    private String specialite;

    /** now = disponible maintenant, soon = bientôt disponible. */
    @Column(nullable = false, length = 10)
    private String disponibilite;

    @Column(length = 40)
    private String attente;

    private double note;
    private int avis;
    private int experience;

    @Column(length = 80)
    private String langues;

    @Column(length = 10)
    private String couleur;

    @OneToOne
    @JoinColumn(name = "utilisateur_id", unique = true)
    private Utilisateur utilisateur;

    /** Présentation affichée aux patients. */
    @Column(length = 1500)
    private String bio;

    /** Parcours professionnel : une expérience par ligne. */
    @Column(length = 2000)
    private String parcours;

    /** Diplômes et formations : une ligne par diplôme. */
    @Column(length = 2000)
    private String formation;

    @Column(name = "lieu_exercice", length = 160)
    private String lieuExercice;

    @Column(name = "maj_le")
    private java.time.Instant majLe;

    protected Medecin() { }

    public Medecin(String nom, String specialite, String disponibilite, String attente,
                   double note, int avis, int experience, String langues, String couleur) {
        this.nom = nom;
        this.specialite = specialite;
        this.disponibilite = disponibilite;
        this.attente = attente;
        this.note = note;
        this.avis = avis;
        this.experience = experience;
        this.langues = langues;
        this.couleur = couleur;
    }

    public Long getId() { return id; }
    public String getNom() { return nom; }
    public String getSpecialite() { return specialite; }
    public String getDisponibilite() { return disponibilite; }
    public String getAttente() { return attente; }
    public double getNote() { return note; }
    public int getAvis() { return avis; }
    public int getExperience() { return experience; }
    public String getLangues() { return langues; }
    public String getCouleur() { return couleur; }
    public Utilisateur getUtilisateur() { return utilisateur; }
    public void setUtilisateur(Utilisateur utilisateur) { this.utilisateur = utilisateur; }
    public String getBio() { return bio; }
    public String getParcours() { return parcours; }
    public String getFormation() { return formation; }
    public String getLieuExercice() { return lieuExercice; }
    public java.time.Instant getMajLe() { return majLe; }
    public void setNom(String nom) { this.nom = nom; }

    /** Mise à jour du profil public par le médecin lui-même. */
    public void majProfil(String specialite, int experience, String langues, String bio,
                          String parcours, String formation, String lieuExercice) {
        this.specialite = specialite;
        this.experience = experience;
        this.langues = langues;
        this.bio = bio;
        this.parcours = parcours;
        this.formation = formation;
        this.lieuExercice = lieuExercice;
        this.majLe = java.time.Instant.now();
    }

    /** now = disponible, soon = bientôt, off = indisponible. */
    public void majDisponibilite(String disponibilite, String attente) {
        this.disponibilite = disponibilite;
        this.attente = attente;
        this.majLe = java.time.Instant.now();
    }
}
