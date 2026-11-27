package cd.docteurx.service;

import cd.docteurx.domain.Medecin;
import cd.docteurx.repository.MedecinRepository;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.CatalogueDtos.MedecinDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/** Médecins de téléconsultation (le catalogue pharmacie est dans OfficineService). */
@Service
public class CatalogueService {

    private final MedecinRepository medecins;
    private final PresenceMedecins presence;

    public CatalogueService(MedecinRepository medecins, PresenceMedecins presence) {
        this.medecins = medecins;
        this.presence = presence;
    }

    private MedecinDto dto(Medecin m) { return MedecinDto.de(m, presence.etat(m)); }

    /**
     * Médecins visibles par les patients : uniquement les comptes validés par l'administration.
     * Disponibles d'abord, puis bientôt disponibles, puis indisponibles.
     */
    @Transactional(readOnly = true)
    public List<MedecinDto> medecins(String disponibilite, String specialite) {
        java.util.Map<String, Integer> ordre = java.util.Map.of("disponible", 0, "consultation", 1, "urgence", 2,
                "bientot", 3, "hors_ligne", 4, "absent", 5);
        return medecins.findAllByOrderByIdAsc().stream()
                .filter(m -> m.getUtilisateur() != null && m.getUtilisateur().estActif())
                .filter(m -> specialite == null || specialite.isBlank() || m.getSpecialite().equalsIgnoreCase(specialite))
                .map(this::dto)
                .filter(d -> disponibilite == null || disponibilite.isBlank() || disponibilite.equals("all")
                        || d.disponibilite().equals(disponibilite))
                .sorted(java.util.Comparator.comparing(d -> ordre.getOrDefault(d.statut(), 9)))
                .toList();
    }

    @Transactional(readOnly = true)
    public MedecinDto medecin(Long id) {
        Medecin m = medecins.findById(id).orElseThrow(() -> ApiException.introuvable("Médecin"));
        if (m.getUtilisateur() == null || !m.getUtilisateur().estActif()) throw ApiException.introuvable("Médecin");
        return dto(m);
    }
}
