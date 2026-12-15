package cd.docteurx.web.dto;

import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;

import java.time.Instant;

/** Objets échangés par /api/auth. */
public final class AuthDtos {
    private AuthDtos() { }

    /**
     * numeroOrdre, specialite et telephone sont obligatoires pour un médecin.
     * cgu : le demandeur accepte les conditions d'utilisation et la politique de confidentialité (obligatoire).
     */
    public record InscriptionRequete(String nom, String email, String motDePasse, String role,
                                     String numeroOrdre, String specialite, String telephone, Boolean cgu,
                                     String officineNom, String officineAdresse, String commune,
                                     String dateNaissance, String sexe) { }

    public record ConnexionRequete(String email, String motDePasse) { }

    public record MotDePasseRequete(String actuel, String nouveau) { }

    /**
     * statut : actif, en_attente, refuse, suspendu. motif : raison d'un refus ou d'une suspension.
     * doitChangerMotDePasse : mot de passe temporaire remis par l'administration.
     * enGarde : opérateur de régulation en service. consentementSante : date du consentement (patients).
     */
    public record UtilisateurDto(Long id, String nom, String email, String role, String statut,
                                 String numeroOrdre, String motif, String telephone,
                                 Boolean doitChangerMotDePasse, Boolean enGarde, Instant consentementSante,
                                 String consentementVersion, java.time.LocalDate dateNaissance, String sexe,
                                 boolean notificationsEmail) {
        public static UtilisateurDto de(Utilisateur u) {
            boolean pro = u.getRole() == Role.MEDECIN || u.getRole() == Role.PHARMACIEN;
            return new UtilisateurDto(u.getId(), u.getNom(), u.getEmail(), u.getRole().code(),
                    u.getStatut().code(), pro ? u.getNumeroOrdre() : null,
                    u.estActif() ? null : u.getMotifDecision(), u.getTelephone(),
                    u.doitChangerMotDePasse() ? Boolean.TRUE : null,
                    u.getRole() == Role.URGENTISTE ? u.estEnGarde() : null,
                    u.getConsentementSanteLe(), u.getConsentementSanteVersion(),
                    u.getRole() == Role.PATIENT ? u.getDateNaissance() : null, u.getRole() == Role.PATIENT ? u.getSexe() : null,
                    u.veutNotificationsEmail());
        }
    }

    public record SessionDto(String jeton, Instant expireLe, UtilisateurDto utilisateur) { }
}
