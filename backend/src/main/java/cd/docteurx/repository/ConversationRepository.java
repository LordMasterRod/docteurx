package cd.docteurx.repository;

import cd.docteurx.domain.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {
    List<Conversation> findByPatientIdOrderByDerniereActiviteDesc(Long patientId);
    List<Conversation> findByMedecinIdOrderByDerniereActiviteDesc(Long medecinId);
    Optional<Conversation> findByIdAndPatientId(Long id, Long patientId);
    Optional<Conversation> findByIdAndMedecinId(Long id, Long medecinId);
    Optional<Conversation> findByPatientIdAndMedecinId(Long patientId, Long medecinId);
}
