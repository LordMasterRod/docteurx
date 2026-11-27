package cd.docteurx.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import cd.docteurx.domain.MouvementStock;

public interface MouvementStockRepository extends JpaRepository<MouvementStock, Long>, JpaSpecificationExecutor<MouvementStock> {

    long countByMedicamentIdAndTypeNot(Long medicamentId, String type);

    @Modifying
    @Query("delete from MouvementStock m where m.medicament.id = :medicament")
    void supprimerDuProduit(Long medicament);
}
