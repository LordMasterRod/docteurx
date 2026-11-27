package cd.docteurx.repository;

import cd.docteurx.domain.DecisionCompte;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DecisionCompteRepository extends JpaRepository<DecisionCompte, Long> {
    List<DecisionCompte> findByUtilisateurIdOrderByCreeLeDescIdDesc(Long utilisateurId);
}
