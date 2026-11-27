package cd.docteurx.web.dto;

import cd.docteurx.domain.Commande;
import cd.docteurx.domain.Medecin;
import cd.docteurx.domain.Medicament;
import java.time.Instant;
import java.util.List;

/** Objets échangés par /api/medecins. */
public final class CatalogueDtos {
    private CatalogueDtos() { }

    /** Fiche publique d'un médecin validé, vue par les patients. */
    public record MedecinDto(Long id, String nom, String specialite, String disponibilite, String attente,
                             double note, int avis, int experience, String langues, String couleur,
                             boolean chatDisponible, String numeroOrdre, String bio, List<String> parcours,
                             List<String> formation, String lieuExercice, String statut) {
        /** disponibilite / attente : état réel (présence, consultation en cours…) calculé par PresenceMedecins. */
        public static MedecinDto de(Medecin m, cd.docteurx.service.PresenceMedecins.Etat e) {
            boolean actif = m.getUtilisateur() != null && m.getUtilisateur().estActif();
            return new MedecinDto(m.getId(), m.getNom(), m.getSpecialite(), e.disponibilite(), e.libelle(),
                    m.getNote(), m.getAvis(), m.getExperience(), m.getLangues(), m.getCouleur(),
                    actif, actif ? m.getUtilisateur().getNumeroOrdre() : null, m.getBio(),
                    CompteDtos.liste(m.getParcours(), "\n"), CompteDtos.liste(m.getFormation(), "\n"),
                    m.getLieuExercice(), e.statut());
        }
    }
}
