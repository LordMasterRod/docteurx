package cd.docteurx.web.dto;

import cd.docteurx.domain.Appel;
import cd.docteurx.domain.Utilisateur;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class AppelDtos {
    private AppelDtos() { }

    /** conversationId (téléconsultation) ou alerteId (urgence), l'un des deux. */
    public record NouvelAppelRequete(Long conversationId, Long alerteId, String type) { }

    public record ReponseRequete(boolean accepte) { }

    /** type : offer, answer ou ice ; donnees : description SDP ou candidat ICE. */
    public record SignalRequete(String type, Object donnees) { }

    /** correspondant = l'autre participant, vu par l'utilisateur qui reçoit l'objet. */
    public record AppelDto(Long id, Long conversationId, Long alerteId, String type, String statut, boolean entrant,
                           String correspondant, Long correspondantId, Instant creeLe, Instant decrocheLe,
                           long duree, String contexte) {
        public static AppelDto pour(Appel a, Utilisateur vu) {
            boolean entrant = a.getAppele().getId().equals(vu.getId());
            Utilisateur autre = a.autre(vu);
            return new AppelDto(a.getId(), a.getConversation() == null ? null : a.getConversation().getId(),
                    a.getAlerte() == null ? null : a.getAlerte().getId(), a.getType(), a.getStatut().name().toLowerCase(),
                    entrant, autre.getNom(), autre.getId(), a.getCreeLe(), a.getDecrocheLe(), a.dureeSecondes(),
                    a.getAlerte() == null ? null : "Urgence · " + a.getAlerte().getSituation());
        }
    }

    /** Poussé en temps réel : evenement = entrant, sonnerie, accepte, refuse, fin, occupe. */
    public record EvenementAppelDto(String evenement, AppelDto appel) { }

    public record SignalDto(Long appelId, String type, Object donnees) { }

    public record ConfigDto(List<Map<String, Object>> iceServers, int sonnerieSecondes) { }
}
