package cd.docteurx.repository;

import cd.docteurx.domain.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findTop50ByDestinataireIdOrderByCreeLeDesc(Long destinataireId);
    long countByDestinataireIdAndLueLeIsNull(Long destinataireId);
    long countByDestinataireIdAndTypeAndReferenceIdAndLueLeIsNull(Long destinataireId, String type, Long referenceId);
    Optional<Notification> findByIdAndDestinataireId(Long id, Long destinataireId);
    Optional<Notification> findFirstByDestinataireIdAndTypeAndReferenceIdAndLueLeIsNullOrderByCreeLeDesc(
            Long destinataireId, String type, Long referenceId);
    long countByDestinataireIdAndTypeAndLueLeIsNull(Long destinataireId, String type);

    /** Page de l'historique : notifications plus anciennes que {@code avantId}, filtrables. */
    @Query("select n from Notification n where n.destinataire.id = :destinataireId " +
            "and n.id < :avantId " +
            "and (:tousTypes = true or n.type in :types) " +
            "and (:nonLues = false or n.lueLe is null) order by n.id desc")
    List<Notification> page(@Param("destinataireId") Long destinataireId, @Param("avantId") Long avantId,
                            @Param("tousTypes") boolean tousTypes,
                            @Param("types") java.util.Collection<String> types, @Param("nonLues") boolean nonLues,
                            org.springframework.data.domain.Pageable page);

    @Modifying
    @Query("update Notification n set n.lueLe = :instant where n.destinataire.id = :destinataireId " +
            "and n.type = :type and n.referenceId = :referenceId and n.lueLe is null")
    int marquerReferenceLue(@Param("destinataireId") Long destinataireId, @Param("type") String type,
                            @Param("referenceId") Long referenceId, @Param("instant") Instant instant);

    @Modifying
    @Query("update Notification n set n.lueLe = :instant where n.destinataire.id = :destinataireId and n.lueLe is null")
    int marquerToutesLues(@Param("destinataireId") Long destinataireId, @Param("instant") Instant instant);

    @Modifying
    @Query("update Notification n set n.lueLe = :instant where n.destinataire.id = :destinataireId " +
            "and n.type = 'CHAT' and n.referenceId = :conversationId and n.lueLe is null")
    int marquerChatLu(@Param("destinataireId") Long destinataireId,
                      @Param("conversationId") Long conversationId, @Param("instant") Instant instant);

    /** Destinataires d'une notification (ex. médecins prévenus d'une demande de consultation). */
    @Query("select distinct n.destinataire.id from Notification n where n.type = :type and n.referenceId = :referenceId")
    List<Long> destinatairesDe(@Param("type") String type, @Param("referenceId") Long referenceId);

    /** Retire une notification devenue sans objet pour tous ses destinataires (sauf {@code sauf}). */
    @Modifying
    @Query("update Notification n set n.lueLe = :instant where n.type = :type and n.referenceId = :referenceId " +
            "and n.lueLe is null and n.destinataire.id <> :sauf")
    int marquerReferenceLuePourTous(@Param("type") String type, @Param("referenceId") Long referenceId,
                                     @Param("sauf") Long sauf, @Param("instant") Instant instant);

    /** Notifications non lues pas encore traitées pour l'envoi par e-mail. */
    @Query("select n from Notification n join fetch n.destinataire where n.lueLe is null and n.emailTraiteLe is null " +
            "and n.creeLe > :depuis order by n.destinataire.id, n.creeLe")
    List<Notification> aEnvoyerParEmail(@Param("depuis") Instant depuis);

    @Modifying
    @Query("update Notification n set n.emailTraiteLe = :instant where n.id in :ids")
    int marquerEmailTraite(@Param("ids") java.util.Collection<Long> ids, @Param("instant") Instant instant);
}
