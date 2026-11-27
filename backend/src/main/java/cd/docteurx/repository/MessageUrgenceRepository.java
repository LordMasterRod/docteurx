package cd.docteurx.repository;

import cd.docteurx.domain.MessageUrgence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MessageUrgenceRepository extends JpaRepository<MessageUrgence, Long> {
    List<MessageUrgence> findByAlerteIdOrderByCreeLeAscIdAsc(Long alerteId);
}
