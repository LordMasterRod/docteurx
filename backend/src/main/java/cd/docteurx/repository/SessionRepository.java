package cd.docteurx.repository;

import cd.docteurx.domain.Session;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.time.Instant;

public interface SessionRepository extends JpaRepository<Session, String> {
    @Modifying
    @Query("delete from Session s where s.expireLe < :maintenant")
    int supprimerExpirees(Instant maintenant);

    /** Ferme toutes les sessions d'un compte (suspension, mot de passe réinitialisé). */
    @Modifying
    @Query("delete from Session s where s.utilisateur.id = :utilisateurId")
    int revoquerToutes(Long utilisateurId);

    /** Ferme les autres appareils après un changement de mot de passe. */
    @Modifying
    @Query("delete from Session s where s.utilisateur.id = :utilisateurId and s.jeton <> :sauf")
    int revoquerAutres(Long utilisateurId, String sauf);
}
