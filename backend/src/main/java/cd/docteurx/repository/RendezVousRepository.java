package cd.docteurx.repository;

import cd.docteurx.domain.RendezVous;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;

public interface RendezVousRepository extends JpaRepository<RendezVous, Long> {
    List<RendezVous> findByDateHeureGreaterThanEqualOrderByDateHeureAsc(LocalDateTime depuis);
    long countByDateHeureBetween(LocalDateTime debut, LocalDateTime fin);
    List<RendezVous> findByDateHeureBetweenOrderByDateHeureAsc(LocalDateTime debut, LocalDateTime fin);
}
