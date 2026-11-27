package cd.docteurx.repository;

import cd.docteurx.domain.Commande;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface CommandeRepository extends JpaRepository<Commande, Long> {
    List<Commande> findByPatientIdOrderByCreeLeDesc(Long patientId);
    List<Commande> findByOfficineIdOrderByCreeLeDesc(Long officineId);
    long countByOfficineIdAndStatutIn(Long officineId, Collection<String> statuts);
}
