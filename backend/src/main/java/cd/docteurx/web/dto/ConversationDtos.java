package cd.docteurx.web.dto;

import cd.docteurx.domain.MessageChat;

import java.time.Instant;

public final class ConversationDtos {
    private ConversationDtos() { }

    public record NouvelleConversationRequete(Long medecinId) { }

    public record NouveauMessageRequete(String contenu) { }

    /** correspondantDetail : spécialité du médecin (vue patient) ou « Patient » (vue médecin). */
    public record ConversationDto(Long id, String correspondant, String correspondantDetail, String dernierMessage,
                                  boolean dernierMessageDeMoi, Instant derniereActivite, long messagesNonLus,
                                  Long medecinId) { }

    /** lu : le destinataire a ouvert la conversation après l'envoi. */
    public record MessageDto(Long id, Long conversationId, Long expediteurId, String expediteur, String contenu,
                             Instant creeLe, boolean lu, String genre, FichierDto fichier) {
        public static MessageDto de(MessageChat message) {
            FichierDto f = message.getFichierNom() == null ? null
                    : new FichierDto(message.getFichierNom(), message.getFichierType(), message.getFichierTaille());
            return new MessageDto(message.getId(), message.getConversation().getId(), message.getExpediteur().getId(),
                    message.getExpediteur().getNom(), message.getContenu(), message.getCreeLe(),
                    message.getLuLe() != null, message.getGenre(), f);
        }
    }

    /** Pièce jointe : le contenu se télécharge sur /conversations/{id}/messages/{messageId}/fichier. */
    public record FichierDto(String nom, String type, Integer taille) { }

    /** donnees : contenu encodé en base64 ; texte : légende facultative. */
    public record FichierRequete(String nom, String type, String donnees, String texte) { }

    /** Signal temps réel : la conversation a changé (nouveau message ou messages lus). */
    public record SignalConversationDto(Long conversationId, String evenement) { }
}
