package cd.docteurx.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import cd.docteurx.domain.CategorieProduit;

public interface CategorieProduitRepository extends JpaRepository<CategorieProduit, Long> {
    List<CategorieProduit> findByOfficineIdOrderByNomAsc(Long officineId);
    Optional<CategorieProduit> findByOfficineIdAndNomIgnoreCase(Long officineId, String nom);
    Optional<CategorieProduit> findByIdAndOfficineId(Long id, Long officineId);
}
