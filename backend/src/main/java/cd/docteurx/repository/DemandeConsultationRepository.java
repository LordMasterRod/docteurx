package cd.docteurx.repository;

import cd.docteurx.domain.DemandeConsultation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DemandeConsultationRepository extends JpaRepository<DemandeConsultation, Long> {

    List<DemandeConsultation> findByStatutOrderByCreeLeAsc(String statut);

    List<DemandeConsultation> findTop10ByPatientIdOrderByCreeLeDesc(Long patientId);

    Optional<DemandeConsultation> findFirstByPatientIdAndStatutOrderByCreeLeDesc(Long patientId, String statut);

    Optional<DemandeConsultation> findFirstByConversationIdOrderByPriseLeDesc(Long conversationId);

    List<DemandeConsultation> findByStatutAndCreeLeBefore(String statut, Instant avant);

    long countByStatut(String statut);

    /**
     * Prise en charge atomique : une seule mise à jour réussit, même si plusieurs médecins
     * cliquent « Accepter » au même instant (la ligne est verrouillée par PostgreSQL).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update DemandeConsultation d set d.statut = 'acceptee', d.medecin = :medecin, d.priseLe = :instant " +
            "where d.id = :id and d.statut = 'en_attente'")
    int prendre(@Param("id") Long id, @Param("medecin") cd.docteurx.domain.Utilisateur medecin, @Param("instant") Instant instant);
}
