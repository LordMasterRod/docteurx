package cd.docteurx.web.dto;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Gestion des comptes par l'administration (/api/admin/utilisateurs). */
public final class UtilisateurAdminDtos {
    private UtilisateurAdminDtos() { }

    public record UtilisateurAdminDto(Long id, String nom, String email, String role, String statut,
                                      String telephone, String numeroOrdre, Instant creeLe, Instant derniereConnexion,
                                      Boolean enGarde, boolean doitChangerMotDePasse, String motif,
                                      Instant consentementSante, Instant cguAccepteesLe) {
        public static UtilisateurAdminDto de(Utilisateur u) {
            return new UtilisateurAdminDto(u.getId(), u.getNom(), u.getEmail(), u.getRole().code(), u.getStatut().code(),
                    u.getTelephone(), u.getNumeroOrdre(), u.getCreeLe(), u.getDerniereConnexion(),
                    u.getRole() == Role.URGENTISTE ? u.estEnGarde() : null, u.doitChangerMotDePasse(),
                    u.getMotifDecision(), u.getConsentementSanteLe(), u.getCguAccepteesLe());
        }
    }

    /** compteurs : nombre de comptes par rôle (patient, medecin, urgentiste, admin). */
    public record ListeUtilisateursDto(List<UtilisateurAdminDto> utilisateurs, Map<String, Long> compteurs) { }

    /** role : urgentiste ou admin (les patients s'inscrivent, les médecins passent par la vérification de l'Ordre). */
    public record NouveauCompteRequete(String nom, String email, String role, String telephone) { }

    /** motDePasseTemporaire : affiché une seule fois à l'administrateur, à transmettre de vive voix ou par SMS. */
    public record CompteCreeDto(UtilisateurAdminDto utilisateur, String motDePasseTemporaire) { }

    public record MotifRequete(String motif) { }
}
