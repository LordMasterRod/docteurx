package cd.docteurx.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import cd.docteurx.domain.FichierMessage;

public interface FichierMessageRepository extends JpaRepository<FichierMessage, Long> {
    Optional<FichierMessage> findByMessageId(Long messageId);
}
