package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Trace non modifiable d'une action sensible : qui, quoi, sur quel dossier ou compte, quand, depuis quelle adresse.
 * Aucune route ne permet de modifier ou supprimer une entrée.
 */
@Entity
@Table(name = "journal_audit", indexes = {
        @Index(name = "idx_audit_quand", columnList = "quand"),
        @Index(name = "idx_audit_cible", columnList = "cible_type,cible_id")
})
public class JournalAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Instant quand;

    /** Vide pour une action anonyme (ex. connexion échouée). */
    @Column(name = "acteur_id", updatable = false)
    private Long acteurId;

    @Column(name = "acteur_nom", length = 120, updatable = false)
    private String acteurNom;

    @Column(name = "acteur_role", length = 20, updatable = false)
    private String acteurRole;

    @Column(nullable = false, length = 40, updatable = false)
    private String action;

    @Column(name = "cible_type", length = 30, updatable = false)
    private String cibleType;

    @Column(name = "cible_id", updatable = false)
    private Long cibleId;

    @Column(length = 500, updatable = false)
    private String detail;

    @Column(length = 60, updatable = false)
    private String ip;

    protected JournalAudit() { }

    public JournalAudit(Utilisateur acteur, String action, String cibleType, Long cibleId, String detail, String ip) {
        this.quand = Instant.now();
        if (acteur != null) {
            this.acteurId = acteur.getId();
            this.acteurNom = acteur.getNom();
            this.acteurRole = acteur.getRole().code();
        }
        this.action = action;
        this.cibleType = cibleType;
        this.cibleId = cibleId;
        this.detail = detail == null ? null : detail.length() > 500 ? detail.substring(0, 497) + "…" : detail;
        this.ip = ip;
    }

    public Long getId() { return id; }
    public Instant getQuand() { return quand; }
    public Long getActeurId() { return acteurId; }
    public String getActeurNom() { return acteurNom; }
    public String getActeurRole() { return acteurRole; }
    public String getAction() { return action; }
    public String getCibleType() { return cibleType; }
    public Long getCibleId() { return cibleId; }
    public String getDetail() { return detail; }
    public String getIp() { return ip; }
}
