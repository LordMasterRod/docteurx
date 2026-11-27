package cd.docteurx.repository;

import cd.docteurx.domain.Offre;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OffreRepository extends JpaRepository<Offre, Long> {
    List<Offre> findByOfficineIdOrderByMedicamentNomAsc(Long officineId);
    Optional<Offre> findByOfficineIdAndMedicamentId(Long officineId, Long medicamentId);
    List<Offre> findAllByOrderByPrixAsc();
}
