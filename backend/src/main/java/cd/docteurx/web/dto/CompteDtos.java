package cd.docteurx.web.dto;

import cd.docteurx.domain.DecisionCompte;
import cd.docteurx.domain.Medecin;
import cd.docteurx.domain.Utilisateur;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/** Comptes professionnels : vérification par l'administration et profil du médecin. */
public final class CompteDtos {
    private CompteDtos() { }

    /** role : medecin ou pharmacien ; officine (pharmacien) : nom, adresse et commune. */
    public record CompteProDto(Long id, String nom, String email, String telephone, String numeroOrdre,
                               String specialite, String lieuExercice, String statut, Instant creeLe,
                               Instant soumisLe, Instant decideLe, String motif, String role,
                               String officine, String officineAdresse, String autorisation) {
        public static CompteProDto de(Utilisateur u, Medecin fiche) { return de(u, fiche, null); }

        public static CompteProDto de(Utilisateur u, Medecin fiche, cd.docteurx.domain.Officine o) {
            return new CompteProDto(u.getId(), u.getNom(), u.getEmail(), u.getTelephone(), u.getNumeroOrdre(),
                    fiche == null ? null : fiche.getSpecialite(),
                    o != null ? o.getCommune() : fiche == null ? null : fiche.getLieuExercice(),
                    u.getStatut().code(), u.getCreeLe(), u.getSoumisLe(), u.getDecideLe(), u.getMotifDecision(),
                    u.getRole().code(), o == null ? null : o.getNom(),
                    o == null ? null : o.getAdresse() + ", " + o.getCommune(), o == null ? null : o.getAutorisation());
        }
    }

    public record DecisionDto(String action, String auteur, String motif, String numeroOrdre, Instant creeLe) {
        public static DecisionDto de(DecisionCompte d) {
            return new DecisionDto(d.getAction(), d.getAuteur() == null ? null : d.getAuteur().getNom(),
                    d.getMotif(), d.getNumeroOrdre(), d.getCreeLe());
        }
    }

    public record DetailCompteDto(CompteProDto compte, List<DecisionDto> historique) { }

    /** motif obligatoire pour un refus ou une suspension. */
    public record DecisionRequete(String motif) { }

    /** Profil complet, vu par le médecin lui-même. */
    public record ProfilMedecinDto(Long ficheId, String nom, String email, String telephone, String numeroOrdre,
                                   String statut, String motif, String specialite, int experience,
                                   List<String> langues, String bio, List<String> parcours, List<String> formation,
                                   String lieuExercice, String disponibilite, String attente, Instant majLe,
                                   List<String> specialites) {
        public static ProfilMedecinDto de(Utilisateur u, Medecin m, List<String> specialites) {
            return new ProfilMedecinDto(m.getId(), u.getNom(), u.getEmail(), u.getTelephone(), u.getNumeroOrdre(),
                    u.getStatut().code(), u.estActif() ? null : u.getMotifDecision(), m.getSpecialite(),
                    m.getExperience(), liste(m.getLangues(), ","), m.getBio(), liste(m.getParcours(), "\n"),
                    liste(m.getFormation(), "\n"), m.getLieuExercice(), m.getDisponibilite(), m.getAttente(),
                    m.getMajLe(), specialites);
        }
    }

    public record ProfilRequete(String telephone, String numeroOrdre, String specialite, Integer experience,
                                List<String> langues, String bio, List<String> parcours, List<String> formation,
                                String lieuExercice) { }

    /** disponibilite : now, soon ou off ; attente : texte libre court (« Dans 15 min »). */
    public record DisponibiliteRequete(String disponibilite, String attente) { }

    /** Découpe un champ texte stocké (séparateur virgule, « · » ou retour à la ligne). */
    public static List<String> liste(String valeur, String separateur) {
        if (valeur == null || valeur.isBlank()) return List.of();
        String[] morceaux = separateur.equals(",") ? valeur.split("[,·]") : valeur.split("\\R");
        return Arrays.stream(morceaux).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
