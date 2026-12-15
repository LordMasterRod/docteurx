package cd.docteurx.repository;

import cd.docteurx.domain.MessageChat;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MessageChatRepository extends JpaRepository<MessageChat, Long> {
    List<MessageChat> findByConversationIdOrderByCreeLeAscIdAsc(Long conversationId);
    Optional<MessageChat> findTopByConversationIdOrderByCreeLeDescIdDesc(Long conversationId);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update MessageChat m set m.luLe = :instant " +
            "where m.conversation.id = :conversationId and m.expediteur.id <> :lecteurId and m.luLe is null")
    int marquerLus(@org.springframework.data.repository.query.Param("conversationId") Long conversationId,
                   @org.springframework.data.repository.query.Param("lecteurId") Long lecteurId,
                   @org.springframework.data.repository.query.Param("instant") java.time.Instant instant);

    long countByConversationIdAndGenreIsNull(Long conversationId);

    /** Toutes les pièces jointes échangées par un patient, avec tous ses médecins (dossier complet). */
    @org.springframework.data.jpa.repository.Query("select m from MessageChat m where m.conversation.patient.id = :patientId " +
            "and m.fichierNom is not null order by m.creeLe desc, m.id desc")
    List<MessageChat> fichiersDuPatient(@org.springframework.data.repository.query.Param("patientId") Long patientId);
}
