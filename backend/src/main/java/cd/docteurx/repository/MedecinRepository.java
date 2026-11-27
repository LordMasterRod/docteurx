package cd.docteurx.repository;

import cd.docteurx.domain.Medecin;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MedecinRepository extends JpaRepository<Medecin, Long> {
    List<Medecin> findAllByOrderByIdAsc();
    Optional<Medecin> findByUtilisateurId(Long utilisateurId);
}
