package cd.docteurx.repository;

import cd.docteurx.domain.Officine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OfficineRepository extends JpaRepository<Officine, Long> {
    Optional<Officine> findByPharmacienId(Long pharmacienId);
    List<Officine> findAllByOrderByNomAsc();
}
