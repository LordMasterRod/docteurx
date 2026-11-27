package cd.docteurx.repository;

import cd.docteurx.domain.Rappel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.time.Instant;

public interface RappelRepository extends JpaRepository<Rappel, Long> {
    @Query("select coalesce(sum(r.destinataires), 0) from Rappel r where r.envoyeLe >= :depuis")
    long totalDestinatairesDepuis(Instant depuis);
}
