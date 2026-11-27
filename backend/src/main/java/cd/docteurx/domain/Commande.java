package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Commande de médicaments adressée à une officine.
 * <pre>
 * a_confirmer ─(pharmacien : stock et ordonnance vérifiés)→ a_payer (Mobile Money) ─(paiement réussi)→ en_preparation
 *             └──────────────────────────────────────────→ en_preparation (paiement à la remise)
 * en_preparation → en_livraison → livree        (livraison)
 * en_preparation → prete        → retiree       (retrait à l'officine)
 * a_confirmer → refusee (motif) ; a_confirmer / a_payer → annulee (patient ou pharmacien)
 * </pre>
 * La remise (livree / retiree) exige le code à 4 chiffres que seul le patient connaît.
 * Les commandes antérieures à la v4.4 (sans officine) gardent leurs anciens statuts.
 */
@Entity
@Table(name = "commande", indexes = @Index(name = "idx_commande_officine", columnList = "officine_id,statut"))
public class Commande {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "patient_id")
    private Utilisateur patient;

    @ManyToOne
    @JoinColumn(name = "officine_id")
    private Officine officine;

    @OneToMany(mappedBy = "commande", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<LigneCommande> lignes = new ArrayList<>();

    /** Total en francs congolais (médicaments + livraison). */
    @Column(nullable = false)
    private int total;

    @Column(name = "frais_livraison")
    private Integer fraisLivraison;

    @Column(name = "ordonnance_requise", nullable = false)
    private boolean ordonnanceRequise;

    /** Ordonnance validée présentée par le patient (médicaments sur prescription). */
    @ManyToOne
    @JoinColumn(name = "ordonnance_id")
    private Ordonnance ordonnance;

    @Column(nullable = false, length = 20)
    private String statut;

    /** livraison ou retrait. */
    @Column(length = 10)
    private String mode;

    @Column(length = 300)
    private String adresse;

    @Column(length = 30)
    private String telephone;

    /** mobile_money ou especes (à la remise). */
    @Column(name = "mode_paiement", length = 20)
    private String modePaiement;

    /** Code de remise communiqué au seul patient. */
    @Column(name = "code_remise", length = 6)
    private String codeRemise;

    /** Motif d'un refus ou d'une annulation. */
    @Column(length = 500)
    private String motif;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "maj_le")
    private Instant majLe;

    @Column(name = "acceptee_le")
    private Instant accepteeLe;

    @Column(name = "payee_le")
    private Instant payeeLe;

    @Column(name = "terminee_le")
    private Instant termineeLe;

    protected Commande() { }

    public Commande(Utilisateur patient) { this.patient = patient; }

    public Commande(Utilisateur patient, Officine officine, String mode, String adresse, String telephone,
                    String modePaiement, String codeRemise) {
        this.patient = patient;
        this.officine = officine;
        this.mode = mode;
        this.adresse = adresse;
        this.telephone = telephone;
        this.modePaiement = modePaiement;
        this.codeRemise = codeRemise;
        this.statut = "a_confirmer";
    }

    @PrePersist
    void avantCreation() {
        if (creeLe == null) creeLe = Instant.now();
        majLe = creeLe;
    }

    /** Ancienne API (catalogue fixe) : conservée pour les commandes sans officine. */
    public void ajouter(Medicament m, int quantite) {
        ajouter(m, quantite, m.getPrix());
        if (officine == null) statut = ordonnanceRequise ? "a_verifier" : "en_livraison";
    }

    public void ajouter(Medicament m, int quantite, int prixUnitaire) {
        lignes.add(new LigneCommande(this, m, quantite, prixUnitaire));
        total += prixUnitaire * quantite;
        if (m.isSurOrdonnance()) ordonnanceRequise = true;
    }

    /** Ligne de spécialité étrangère : commandée sur importation, livrée sous {@code jours} jours. */
    public void ajouterImportation(Medicament m, int quantite, int prixUnitaire, int jours) {
        ajouter(m, quantite, prixUnitaire);
        lignes.get(lignes.size() - 1).setImportJours(jours);
    }

    /** Délai le plus long des spécialités étrangères de la commande (null si tout est en stock). */
    public Integer getDelaiImportJours() {
        return lignes.stream().map(LigneCommande::getImportJours).filter(java.util.Objects::nonNull).max(Integer::compare).orElse(null);
    }

    public void ajouterLivraison(int frais) {
        this.fraisLivraison = frais;
        this.total += frais;
    }

    public void passer(String nouveau) {
        this.statut = nouveau;
        this.majLe = Instant.now();
        switch (nouveau) {
            case "a_payer", "en_preparation" -> { if (accepteeLe == null) accepteeLe = majLe; }
            case "livree", "retiree", "refusee", "annulee" -> termineeLe = majLe;
            default -> { }
        }
    }

    public void payee() { this.payeeLe = Instant.now(); }
    public void setMotif(String motif) { this.motif = motif; }
    public void setOrdonnance(Ordonnance o) { this.ordonnance = o; }

    public int sousTotal() { return total - (fraisLivraison == null ? 0 : fraisLivraison); }

    public Long getId() { return id; }
    public Utilisateur getPatient() { return patient; }
    public Officine getOfficine() { return officine; }
    public List<LigneCommande> getLignes() { return lignes; }
    public int getTotal() { return total; }
    public Integer getFraisLivraison() { return fraisLivraison; }
    public boolean isOrdonnanceRequise() { return ordonnanceRequise; }
    public Ordonnance getOrdonnance() { return ordonnance; }
    public String getStatut() { return statut; }
    public String getMode() { return mode; }
    public String getAdresse() { return adresse; }
    public String getTelephone() { return telephone; }
    public String getModePaiement() { return modePaiement; }
    public String getCodeRemise() { return codeRemise; }
    public String getMotif() { return motif; }
    public Instant getCreeLe() { return creeLe; }
    public Instant getMajLe() { return majLe; }
    public Instant getAccepteeLe() { return accepteeLe; }
    public Instant getPayeeLe() { return payeeLe; }
    public Instant getTermineeLe() { return termineeLe; }
}
