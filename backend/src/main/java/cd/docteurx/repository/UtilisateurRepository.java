package cd.docteurx.repository;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface UtilisateurRepository extends JpaRepository<Utilisateur, Long> {
    Optional<Utilisateur> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    long countByRole(Role role);
    List<Utilisateur> findAllByRole(Role role);
    Optional<Utilisateur> findByNumeroOrdreIgnoreCase(String numeroOrdre);
    List<Utilisateur> findAllByRoleOrderByIdDesc(Role role);

    /** Médecins dont le compte est actif (statut ACTIF ou ancien compte sans statut). */
    @org.springframework.data.jpa.repository.Query(
            "select u from Utilisateur u where u.role = cd.docteurx.domain.Role.MEDECIN " +
            "and (u.statut is null or u.statut = cd.docteurx.domain.StatutCompte.ACTIF)")
    List<Utilisateur> medecinsActifs();

    @org.springframework.data.jpa.repository.Query(
            "select count(u) from Utilisateur u where u.role in (cd.docteurx.domain.Role.MEDECIN, cd.docteurx.domain.Role.PHARMACIEN) " +
            "and u.statut = cd.docteurx.domain.StatutCompte.EN_ATTENTE")
    long compterMedecinsEnAttente();

    /** Comptes actifs d'un rôle (statut ACTIF ou ancien compte sans statut). */
    @org.springframework.data.jpa.repository.Query(
            "select u from Utilisateur u where u.role = :role " +
            "and (u.statut is null or u.statut = cd.docteurx.domain.StatutCompte.ACTIF)")
    List<Utilisateur> actifsDuRole(Role role);

    /** Opérateurs de régulation actifs et en garde. */
    @org.springframework.data.jpa.repository.Query(
            "select u from Utilisateur u where u.role = cd.docteurx.domain.Role.URGENTISTE and u.enGarde = true " +
            "and (u.statut is null or u.statut = cd.docteurx.domain.StatutCompte.ACTIF)")
    List<Utilisateur> operateursEnGarde();
}
