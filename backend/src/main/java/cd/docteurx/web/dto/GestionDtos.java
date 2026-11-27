package cd.docteurx.web.dto;

import java.time.Instant;

import cd.docteurx.domain.CategorieProduit;
import cd.docteurx.domain.MouvementStock;

/** Gestion de l'officine par le pharmacien : catégories, produits, mouvements de stock. */
public final class GestionDtos {
    private GestionDtos() { }

    /** propre = créée par l'officine (modifiable) ; sinon catégorie du catalogue commun. */
    public record CategorieDto(Long id, String nom, String description, boolean propre, long produits) {
        public static CategorieDto de(CategorieProduit c, long produits) {
            return new CategorieDto(c.getId(), c.getNom(), c.getDescription(), true, produits);
        }
    }

    public record CategorieRequete(String nom, String description) { }

    public record ProduitOfficineDto(Long id, String nom, String categorie, String forme, boolean surOrdonnance,
                                     String description, Integer prix, int stock, String delai, boolean archive,
                                     long ventes, Instant creeLe, Integer importJours) { }

    public record ProduitRequete(String nom, String categorie, String forme, Boolean surOrdonnance, String description,
                                 Integer prix, Integer stock, String delai, Integer importJours) { }

    /** type : entree, sortie ou inventaire (quantite = stock compté). */
    public record MouvementRequete(String type, Integer quantite, String motif) { }

    public record MouvementDto(Long id, Instant quand, Long medicamentId, String medicament, String type, int quantite,
                               int stockApres, String motif, String auteur, Long commandeId) {
        public static MouvementDto de(MouvementStock m) {
            return new MouvementDto(m.getId(), m.getQuand(), m.getMedicament().getId(), m.getMedicament().getNom(),
                    m.getType(), m.getQuantite(), m.getStockApres(), m.getMotif(), m.getAuteurNom(), m.getCommandeId());
        }
    }

    /** Résultat d'une suppression : supprime (jamais vendu) ou archive (conservé pour l'historique). */
    public record SuppressionDto(String resultat, String message) { }
}
