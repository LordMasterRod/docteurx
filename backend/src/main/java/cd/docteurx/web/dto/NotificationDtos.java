package cd.docteurx.web.dto;

import cd.docteurx.domain.Notification;

import java.time.Instant;
import java.util.List;

public final class NotificationDtos {
    private NotificationDtos() { }

    public record NotificationDto(Long id, String type, String titre, String contenu, String lien,
                                  Long referenceId, Instant creeLe, boolean lue, int compteur) {
        public static NotificationDto de(Notification notification) {
            return new NotificationDto(notification.getId(), notification.getType(), notification.getTitre(),
                    notification.getContenu(), notification.getLien(), notification.getReferenceId(),
                    notification.getCreeLe(), notification.getLueLe() != null, notification.getCompteur());
        }
    }

    /** {@code suite} = true quand une page plus ancienne existe (bouton « Charger plus »). */
    public record ListeNotificationsDto(long nonLues, List<NotificationDto> notifications, boolean suite) { }

    /** Compteurs des pastilles du menu, selon le rôle. */
    /** commandesATraiter : commandes à confirmer ou à préparer dans l'officine du pharmacien. */
    public record ResumeDto(long nonLues, long conversationsNonLues, long ordonnancesEnAttente,
                            long comptesAVerifier, long urgencesOuvertes, String statutCompte,
                            long commandesATraiter, long demandesEnAttente) {
        public ResumeDto avecDemandes(long n) {
            return new ResumeDto(nonLues, conversationsNonLues, ordonnancesEnAttente, comptesAVerifier,
                    urgencesOuvertes, statutCompte, commandesATraiter, n);
        }
    }

    /** Poussé en temps réel à chaque nouvelle notification. */
    public record EvenementNotificationDto(NotificationDto notification, long nonLues) { }

    public record TicketDto(String ticket) { }
}
