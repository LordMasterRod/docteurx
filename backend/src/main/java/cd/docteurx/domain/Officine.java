package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Officine tenue par un pharmacien vérifié. Elle n'apparaît aux patients que si son pharmacien
 * est actif et qu'elle est ouverte aux commandes.
 */
@Entity
@Table(name = "officine")
public class Officine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false)
    @JoinColumn(name = "pharmacien_id", nullable = false, unique = true)
    private Utilisateur pharmacien;

    @Column(nullable = false, length = 120)
    private String nom;

    @Column(nullable = false, length = 250)
    private String adresse;

    @Column(nullable = false, length = 80)
    private String commune;

    @Column(length = 30)
    private String telephone;

    @Column(length = 120)
    private String horaires;

    /** Numéro de l'autorisation d'ouverture de l'officine. */
    @Column(name = "autorisation", length = 60)
    private String autorisation;

    @Column(nullable = false)
    private boolean ouverte = true;

    @Column(nullable = false)
    private boolean livraison = true;

    /** Frais de livraison en francs congolais. */
    @Column(name = "frais_livraison", nullable = false)
    private int fraisLivraison = 2000;

    @Column(name = "maj_le")
    private Instant majLe;

    protected Officine() { }

    public Officine(Utilisateur pharmacien, String nom, String adresse, String commune, String telephone) {
        this.pharmacien = pharmacien;
        this.nom = nom;
        this.adresse = adresse;
        this.commune = commune;
        this.telephone = telephone;
        this.majLe = Instant.now();
    }

    public void maj(String nom, String adresse, String commune, String telephone, String horaires, String autorisation,
                    boolean ouverte, boolean livraison, int fraisLivraison) {
        this.nom = nom;
        this.adresse = adresse;
        this.commune = commune;
        this.telephone = telephone;
        this.horaires = horaires;
        this.autorisation = autorisation;
        this.ouverte = ouverte;
        this.livraison = livraison;
        this.fraisLivraison = fraisLivraison;
        this.majLe = Instant.now();
    }

    public void fermer() { this.ouverte = false; this.majLe = Instant.now(); }

    /** Visible et commandable par les patients. */
    public boolean disponible() { return ouverte && pharmacien.estActif(); }

    public Long getId() { return id; }
    public Utilisateur getPharmacien() { return pharmacien; }
    public String getNom() { return nom; }
    public String getAdresse() { return adresse; }
    public String getCommune() { return commune; }
    public String getTelephone() { return telephone; }
    public String getHoraires() { return horaires; }
    public String getAutorisation() { return autorisation; }
    public boolean isOuverte() { return ouverte; }
    public boolean isLivraison() { return livraison; }
    public int getFraisLivraison() { return fraisLivraison; }
    public Instant getMajLe() { return majLe; }
}
