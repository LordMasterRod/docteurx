package cd.docteurx.web.dto;

import cd.docteurx.domain.AlerteUrgence;
import cd.docteurx.domain.MessageUrgence;
import cd.docteurx.domain.Role;

import java.time.Instant;
import java.util.List;

public final class UrgenceDtos {
    private UrgenceDtos() { }

    /** source : urgence (page Urgence) ou pre_diagnostic. */
    public record NouvelleAlerteRequete(String situation, String description, String telephone, String adresse,
                                        Double latitude, Double longitude, String source) { }

    public record MessageRequete(String contenu) { }

    public record ClotureRequete(String note) { }

    /**
     * Étape d'ambulance enregistrée par l'opérateur : engagee (service obligatoire), sur_place,
     * transport (destination), arrivee, annulee (note).
     */
    public record AmbulanceRequete(String etape, String service, String vehicule, String telephone,
                                   String destination, String note) { }

    public record GardeRequete(Boolean enGarde) { }

    /** Opérateurs de régulation en garde (le compte courant compris). */
    public record GardeDto(boolean enGarde, java.time.Instant depuis, long operateursEnGarde) { }

    public record AmbulanceDto(String etape, String service, String vehicule, String telephone,
                               String destination, Instant majLe) {
        static AmbulanceDto de(AlerteUrgence a) {
            if (a.getAmbulanceEtape() == null) return null;
            return new AmbulanceDto(a.getAmbulanceEtape(), a.getAmbulanceService(), a.getAmbulanceVehicule(),
                    a.getAmbulanceTelephone(), a.getAmbulanceDestination(), a.getAmbulanceMajLe());
        }
    }

    /**
     * relayee : l'alerte, restée sans prise en charge, a été transmise à l'équipe médicale.
     * prisEnChargeParId : permet au patient de rappeler l'opérateur qui le suit.
     */
    public record AlerteDto(Long id, String patient, String situation, String description, String telephone,
                            String adresse, Double latitude, Double longitude, String source, String statut,
                            String prisEnChargePar, Long prisEnChargeParId, String prisEnChargeParRole,
                            String noteCloture, Instant creeLe, Instant majLe, Instant relayeeLe,
                            AmbulanceDto ambulance) {
        public static AlerteDto de(AlerteUrgence a) {
            var p = a.getPrisEnChargePar();
            return new AlerteDto(a.getId(), a.getPatient().getNom(), a.getSituation(), a.getDescription(),
                    a.getTelephone(), a.getAdresse(), a.getLatitude(), a.getLongitude(), a.getSource(),
                    a.getStatut().code(), p == null ? null : p.getNom(), p == null ? null : p.getId(),
                    p == null ? null : p.getRole().code(),
                    a.getNoteCloture(), a.getCreeLe(), a.getMajLe(), a.getRelayeeLe(), AmbulanceDto.de(a));
        }
    }

    /** systeme = vrai pour les messages automatiques (prise en charge, ambulance, clôture). */
    public record MessageUrgenceDto(Long id, Long expediteurId, String expediteur, boolean soignant, boolean systeme,
                                    String contenu, Instant creeLe) {
        public static MessageUrgenceDto de(MessageUrgence m) {
            var e = m.getExpediteur();
            return new MessageUrgenceDto(m.getId(), e == null ? null : e.getId(), e == null ? "Docteur X" : e.getNom(),
                    e != null && e.getRole() != Role.PATIENT, e == null, m.getContenu(), m.getCreeLe());
        }
    }

    public record DetailAlerteDto(AlerteDto alerte, List<MessageUrgenceDto> messages) { }

    public record SignalUrgenceDto(Long alerteId, String evenement) { }
}
