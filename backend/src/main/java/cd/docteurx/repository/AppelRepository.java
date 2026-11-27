package cd.docteurx.repository;

import cd.docteurx.domain.Appel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface AppelRepository extends JpaRepository<Appel, Long> {
    List<Appel> findByStatutInAndCreeLeBefore(Collection<Appel.Statut> statuts, Instant avant);
    List<Appel> findByConversationIdAndStatutIn(Long conversationId, Collection<Appel.Statut> statuts);

    /** Appels actifs (sonnerie ou en cours) d'un utilisateur, appelant ou appelé. */
    @Query("select a from Appel a where (a.appelant.id = :id or a.appele.id = :id) and a.statut in :statuts")
    List<Appel> actifsDe(@Param("id") Long utilisateurId, @Param("statuts") Collection<Appel.Statut> statuts);
}
