package cd.docteurx.repository;

import cd.docteurx.domain.AlerteUrgence;
import cd.docteurx.domain.StatutUrgence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AlerteUrgenceRepository extends JpaRepository<AlerteUrgence, Long> {
    List<AlerteUrgence> findByPatientIdOrderByCreeLeDesc(Long patientId);
    Optional<AlerteUrgence> findByIdAndPatientId(Long id, Long patientId);
    List<AlerteUrgence> findByStatutInOrderByCreeLeDesc(Collection<StatutUrgence> statuts);
    List<AlerteUrgence> findTop100ByOrderByCreeLeDesc();
    long countByStatut(StatutUrgence statut);
    long countByPrisEnChargeParIdAndStatut(Long soignantId, StatutUrgence statut);
    /** Alertes ouvertes, pas encore relayées, plus anciennes que le délai de relais. */
    List<AlerteUrgence> findByStatutAndRelayeeLeIsNullAndCreeLeBefore(StatutUrgence statut, Instant avant);
}
