package cd.docteurx.repository;

import cd.docteurx.domain.PieceJointe;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PieceJointeRepository extends JpaRepository<PieceJointe, Long> {
    long countByOrdonnanceId(Long ordonnanceId);
    Optional<PieceJointe> findByIdAndOrdonnanceId(Long id, Long ordonnanceId);

    /** Identifiants des photos par ordonnance, sans charger les images. */
    @Query("select p.ordonnance.id, p.id from PieceJointe p where p.ordonnance.id in :ids order by p.id")
    List<Object[]> idsParOrdonnance(@Param("ids") Collection<Long> ordonnanceIds);
}
