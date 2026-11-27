package cd.docteurx.repository;

import cd.docteurx.domain.Paiement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaiementRepository extends JpaRepository<Paiement, Long> {
    List<Paiement> findByCommandeIdOrderByIdDesc(Long commandeId);
    Optional<Paiement> findByReference(String reference);
    Optional<Paiement> findByReferenceFournisseur(String referenceFournisseur);
    List<Paiement> findByStatutAndCreeLeBefore(Paiement.Statut statut, Instant avant);
    List<Paiement> findByStatutIn(Collection<Paiement.Statut> statuts);
}
