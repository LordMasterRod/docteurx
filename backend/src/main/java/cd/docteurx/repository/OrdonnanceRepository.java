package cd.docteurx.repository;

import cd.docteurx.domain.Ordonnance;
import cd.docteurx.domain.StatutOrdonnance;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;

public interface OrdonnanceRepository extends JpaRepository<Ordonnance, Long> {
    List<Ordonnance> findAllByOrderByCreeLeDesc();
    List<Ordonnance> findByPatientIdOrderByCreeLeDesc(Long patientId);
    List<Ordonnance> findByCreeLeAfter(Instant depuis);
    long countByStatut(StatutOrdonnance statut);
    java.util.Optional<Ordonnance> findByCodeVerificationIgnoreCase(String code);
    List<Ordonnance> findByCodeVerificationIsNullAndStatutIn(java.util.Collection<StatutOrdonnance> statuts);
}
