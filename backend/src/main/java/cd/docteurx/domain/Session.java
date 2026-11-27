package cd.docteurx.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Jeton de session remis à la connexion (en-tête Authorization: Bearer …). */
@Entity
@Table(name = "session_utilisateur")
public class Session {

    @Id
    @Column(length = 64)
    private String jeton;

    @ManyToOne(optional = false)
    @JoinColumn(name = "utilisateur_id")
    private Utilisateur utilisateur;

    @Column(name = "expire_le", nullable = false)
    private Instant expireLe;

    protected Session() { }

    public Session(String jeton, Utilisateur utilisateur, Instant expireLe) {
        this.jeton = jeton;
        this.utilisateur = utilisateur;
        this.expireLe = expireLe;
    }

    public String getJeton() { return jeton; }
    public Utilisateur getUtilisateur() { return utilisateur; }
    public Instant getExpireLe() { return expireLe; }
    public boolean estExpiree() { return Instant.now().isAfter(expireLe); }
}
