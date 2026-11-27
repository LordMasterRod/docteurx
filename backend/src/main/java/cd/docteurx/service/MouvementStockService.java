package cd.docteurx.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import cd.docteurx.domain.MouvementStock;
import cd.docteurx.domain.Offre;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.MouvementStockRepository;
import cd.docteurx.web.dto.GestionDtos.MouvementDto;

/** Trace chaque variation de stock d'une officine (dans la transaction de l'opération). */
@Service
public class MouvementStockService {

    private final MouvementStockRepository mouvements;

    public MouvementStockService(MouvementStockRepository mouvements) { this.mouvements = mouvements; }

    /** À appeler après la modification du stock de l'offre. Une variation nulle n'est pas tracée (sauf référencement). */
    @Transactional(propagation = Propagation.REQUIRED)
    public void noter(Offre x, String type, int variation, String motif, Utilisateur auteur, Long commandeId) {
        if (variation == 0 && !MouvementStock.REFERENCEMENT.equals(type)) return;
        mouvements.save(new MouvementStock(x.getOfficine(), x.getMedicament(), type, variation, x.getStock(),
                motif == null ? null : motif.length() > 200 ? motif.substring(0, 200) : motif, auteur, commandeId));
    }

    @Transactional(readOnly = true)
    public List<MouvementDto> chercher(Long officineId, Long medicamentId, String type, Long avant, int limite) {
        Specification<MouvementStock> spec = (root, q, cb) -> {
            List<jakarta.persistence.criteria.Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("officine").get("id"), officineId));
            if (medicamentId != null) p.add(cb.equal(root.get("medicament").get("id"), medicamentId));
            if (type != null && !type.isBlank()) p.add(cb.equal(root.get("type"), type.trim()));
            if (avant != null) p.add(cb.lessThan(root.get("id"), avant));
            return cb.and(p.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return mouvements.findAll(spec, PageRequest.of(0, Math.max(1, Math.min(limite, 500)), Sort.by(Sort.Direction.DESC, "id")))
                .stream().map(MouvementDto::de).toList();
    }
}
