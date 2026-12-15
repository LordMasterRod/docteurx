package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Compte de la plateforme (patient, médecin ou administrateur). */
@Entity
@Table(name = "utilisateur")
public class Utilisateur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nom;

    @Column(nullable = false, unique = true, length = 160)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    /** Empreinte BCrypt du mot de passe. */
    @Column(name = "mot_de_passe", nullable = false, length = 100)
    private String motDePasse;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    /** Statut du compte (colonne nullable pour migrer les comptes existants au démarrage). */
    @Enumerated(EnumType.STRING)
    @Column(name = "statut_compte", length = 20)
    private StatutCompte statut;

    /** Numéro d'inscription au tableau de l'Ordre (médecins), unique sur la plateforme. */
    @Column(name = "numero_ordre", unique = true, length = 40)
    private String numeroOrdre;

    @Column(length = 30)
    private String telephone;

    /** Patient : date de naissance et sexe (F ou M), indispensables à la prescription. */
    @Column(name = "date_naissance")
    private java.time.LocalDate dateNaissance;

    @Column(length = 1)
    private String sexe;

    /** Date de la dernière demande de vérification envoyée à l'administration. */
    @Column(name = "soumis_le")
    private Instant soumisLe;

    /** Dernière décision de l'administration (motif d'un refus ou d'une suspension). */
    @Column(name = "motif_decision", length = 500)
    private String motifDecision;

    @Column(name = "decide_le")
    private Instant decideLe;

    /** Opérateur de régulation : en garde (reçoit les alertes en premier) ou hors garde. */
    @Column(name = "en_garde")
    private Boolean enGarde;

    @Column(name = "garde_depuis")
    private Instant gardeDepuis;

    /** Mot de passe temporaire remis par l'administration : à changer à la première connexion. */
    @Column(name = "doit_changer_mdp")
    private Boolean doitChangerMotDePasse;

    @Column(name = "derniere_connexion")
    private Instant derniereConnexion;

    /** Acceptation des conditions d'utilisation (date et version du texte). */
    @Column(name = "cgu_acceptees_le")
    private Instant cguAccepteesLe;

    @Column(name = "cgu_version", length = 20)
    private String cguVersion;

    /** Consentement explicite au traitement des données de santé (pré-diagnostic). Retirable. */
    @Column(name = "consentement_sante_le")
    private Instant consentementSanteLe;

    @Column(name = "consentement_sante_version", length = 20)
    private String consentementSanteVersion;

    /** Copie des notifications par e-mail quand l'utilisateur n'est pas connecté (null = oui). */
    @Column(name = "notifications_email")
    private Boolean notificationsEmail;

    protected Utilisateur() { }

    public boolean veutNotificationsEmail() { return !Boolean.FALSE.equals(notificationsEmail); }
    public void setNotificationsEmail(boolean v) { this.notificationsEmail = v; }

    public Utilisateur(String nom, String email, Role role, String motDePasse) {
        this.nom = nom;
        this.email = email;
        this.role = role;
        this.motDePasse = motDePasse;
    }

    @PrePersist
    void avantCreation() { if (creeLe == null) creeLe = Instant.now(); }

    public Long getId() { return id; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getEmail() { return email; }
    public Role getRole() { return role; }
    public String getMotDePasse() { return motDePasse; }
    public void setMotDePasse(String motDePasse) { this.motDePasse = motDePasse; }
    public Instant getCreeLe() { return creeLe; }

    /** Un compte sans statut (créé avant la gestion des statuts) est considéré actif. */
    public StatutCompte getStatut() { return statut == null ? StatutCompte.ACTIF : statut; }
    public StatutCompte getStatutBrut() { return statut; }
    public void setStatut(StatutCompte statut) { this.statut = statut; }
    public boolean estActif() { return getStatut() == StatutCompte.ACTIF; }
    public String getNumeroOrdre() { return numeroOrdre; }
    public void setNumeroOrdre(String numeroOrdre) { this.numeroOrdre = numeroOrdre; }
    public String getTelephone() { return telephone; }
    public void setTelephone(String telephone) { this.telephone = telephone; }
    public java.time.LocalDate getDateNaissance() { return dateNaissance; }
    public String getSexe() { return sexe; }
    public void setIdentite(java.time.LocalDate dateNaissance, String sexe) {
        if (dateNaissance != null) this.dateNaissance = dateNaissance;
        if (sexe != null) this.sexe = sexe;
    }
    public boolean identiteComplete() { return dateNaissance != null && sexe != null; }
    public Instant getSoumisLe() { return soumisLe; }
    public void setSoumisLe(Instant soumisLe) { this.soumisLe = soumisLe; }
    public String getMotifDecision() { return motifDecision; }
    public Instant getDecideLe() { return decideLe; }

    public boolean estEnGarde() { return Boolean.TRUE.equals(enGarde); }
    public Instant getGardeDepuis() { return gardeDepuis; }
    public void setEnGarde(boolean garde) {
        this.enGarde = garde;
        this.gardeDepuis = garde ? Instant.now() : null;
    }
    public boolean doitChangerMotDePasse() { return Boolean.TRUE.equals(doitChangerMotDePasse); }
    public void setDoitChangerMotDePasse(boolean v) { this.doitChangerMotDePasse = v; }
    public Instant getDerniereConnexion() { return derniereConnexion; }
    public void connecte() { this.derniereConnexion = Instant.now(); }
    public Instant getCguAccepteesLe() { return cguAccepteesLe; }
    public String getCguVersion() { return cguVersion; }
    public void accepterCgu(String version) { this.cguAccepteesLe = Instant.now(); this.cguVersion = version; }
    public Instant getConsentementSanteLe() { return consentementSanteLe; }
    public String getConsentementSanteVersion() { return consentementSanteVersion; }
    public void consentirSante(String version) { this.consentementSanteLe = Instant.now(); this.consentementSanteVersion = version; }
    public void retirerConsentementSante() { this.consentementSanteLe = null; this.consentementSanteVersion = null; }

    /** Enregistre une décision de l'administration sur ce compte. */
    public void decider(StatutCompte nouveau, String motif) {
        this.statut = nouveau;
        this.motifDecision = motif;
        this.decideLe = Instant.now();
    }

    /** (Re)soumet le compte à la vérification de l'administration. */
    public void soumettre() {
        this.statut = StatutCompte.EN_ATTENTE;
        this.soumisLe = Instant.now();
    }
}
