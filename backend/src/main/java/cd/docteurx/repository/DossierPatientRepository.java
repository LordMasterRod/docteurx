package cd.docteurx.repository;

import cd.docteurx.domain.DossierPatient;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DossierPatientRepository extends JpaRepository<DossierPatient, Long> {
    List<DossierPatient> findAllByOrderByCodeAsc();
    Optional<DossierPatient> findByCode(String code);
    Optional<DossierPatient> findByUtilisateurId(Long utilisateurId);
}
