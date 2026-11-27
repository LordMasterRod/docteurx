package cd.docteurx.repository;

import cd.docteurx.domain.Medicament;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface MedicamentRepository extends JpaRepository<Medicament, Long> {
    List<Medicament> findAllByOrderByIdAsc();

    /** Produits d'une officine (créés par son pharmacien). */
    List<Medicament> findByOfficineIdOrderByNomAsc(Long officineId);

    /** Catégories du catalogue commun. */
    @Query("select distinct m.categorie from Medicament m where m.officine is null order by m.categorie")
    List<String> categoriesCommunes();

    @Query("select count(m) from Medicament m where m.officine.id = :officine and lower(m.categorie) = lower(:categorie)")
    long compterDansCategorie(Long officine, String categorie);

    @Query("select count(l) from LigneCommande l where l.medicament.id = :id")
    long compterVentes(Long id);

    @Query("select m from Medicament m where lower(m.nom) = lower(:nom) and (m.officine is null or m.officine.id = :officine)")
    List<Medicament> homonymes(String nom, Long officine);
}
