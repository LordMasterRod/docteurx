package cd.docteurx.web.dto;

import cd.docteurx.domain.*;

import java.time.Instant;
import java.util.List;

/** Officines, stock, commandes et paiements (/api/officine, /api/commandes, /api/paiements). */
public final class PharmacieDtos {
    private PharmacieDtos() { }

    /* ─────────── Officine et stock ─────────── */

    public record OfficineDto(Long id, String nom, String adresse, String commune, String telephone, String horaires,
                              String autorisation, boolean ouverte, boolean livraison, int fraisLivraison,
                              boolean visible, String statutPharmacien, String pharmacien) {
        public static OfficineDto de(Officine o) {
            return new OfficineDto(o.getId(), o.getNom(), o.getAdresse(), o.getCommune(), o.getTelephone(), o.getHoraires(),
                    o.getAutorisation(), o.isOuverte(), o.isLivraison(), o.getFraisLivraison(), o.disponible(),
                    o.getPharmacien().getStatut().code(), o.getPharmacien().getNom());
        }
    }

    public record OfficineRequete(String nom, String adresse, String commune, String telephone, String horaires,
                                  String autorisation, Boolean ouverte, Boolean livraison, Integer fraisLivraison) { }

    /** Ligne de stock d'une officine (enStock = stock > 0). */
    public record OffreDto(Long medicamentId, String medicament, String categorie, String forme, boolean surOrdonnance,
                           Integer prix, int stock, String delai, boolean referencee, Instant majLe,
                           boolean propre, Integer importJours) { }

    /** importJours : spécialité étrangère commandable sur importation, livrée sous N jours (vide ou 0 = non). */
    public record OffreRequete(Long medicamentId, Integer prix, Integer stock, String delai, Integer importJours) { }

    /* ─────────── Catalogue patient ─────────── */

    /** Médicament vu par le patient : meilleur prix et nombre d'officines qui l'ont en stock. */
    public record ProduitDto(Long id, String nom, String categorie, String forme, boolean surOrdonnance,
                             Integer prixMin, int officines, boolean enStock, String delai,
                             Integer importJours) { }

    public record LigneRequete(Long medicamentId, int quantite) { }

    public record DevisRequete(List<LigneRequete> lignes) { }

    /** Proposition d'une officine pour le panier : complet = tout est en stock dans les quantités voulues. */
    public record DevisDto(Long officineId, String nom, String adresse, String commune, String horaires,
                           boolean livraison, int fraisLivraison, int sousTotal, boolean complet, List<String> manquants,
                           Integer importJours) { }

    /** mode : livraison ou retrait ; modePaiement : mobile_money ou especes. */
    public record CommandeRequete(Long officineId, List<LigneRequete> lignes, String mode, String adresse,
                                  String telephone, Long ordonnanceId, String modePaiement) { }

    public record MotifRequete(String motif) { }

    public record RemiseRequete(String code) { }

    public record PaiementRequete(String operateur, String telephone) { }

    public record SimulationRequete(Boolean accepte) { }

    /* ─────────── Commandes ─────────── */

    public record LigneDto(Long medicamentId, String medicament, int quantite, int prixUnitaire, boolean surOrdonnance,
                           Integer importJours) { }

    public record PaiementDto(Long id, String operateur, String telephone, int montant, String devise, String statut,
                              String fournisseur, String reference, String message, Instant creeLe, Instant majLe) {
        public static PaiementDto de(Paiement p) {
            return new PaiementDto(p.getId(), p.getOperateur(), p.getTelephone(), p.getMontant(), p.getDevise(),
                    p.getStatut().name().toLowerCase(), p.getFournisseur(), p.getReference(), p.getMessage(),
                    p.getCreeLe(), p.getMajLe());
        }
    }

    /** Ordonnance jointe, telle que le pharmacien doit la contrôler. */
    public record OrdonnanceJointeDto(Long id, String code, String patient, String medecin, String medecinNumeroOrdre,
                                      String statut, Instant traiteeLe, List<String> medicaments, String note,
                                      Instant delivreeLe, String delivreePar, boolean valable,
                                      String patientAge, String patientSexe) {
        public static OrdonnanceJointeDto de(Ordonnance o) {
            return new OrdonnanceJointeDto(o.getId(), o.getCodeVerification(), o.getPatientNom(),
                    o.getMedecin() == null ? null : o.getMedecin().getNom(),
                    o.getMedecin() == null ? null : o.getMedecin().getNumeroOrdre(),
                    o.getStatut().code(), o.getTraiteeLe(), List.copyOf(o.getMedicaments()), o.getNoteMedecin(),
                    o.getDelivreeLe(), o.getDelivreePar() == null ? null : o.getDelivreePar().getNom(),
                    o.getStatut() == StatutOrdonnance.VALIDEE || o.getStatut() == StatutOrdonnance.MODIFIEE,
                    o.getPatientAge(), o.getPatientSexe());
        }
    }

    /**
     * Vue d'une commande. codeRemise n'est rempli que pour le patient ; patient / telephone / adresse
     * pour le pharmacien. nonPrescrits : médicaments sur ordonnance absents du texte de l'ordonnance.
     */
    public record CommandeDto(Long id, String statut, Long officineId, String officine, String officineAdresse,
                              String officineTelephone, String mode, String adresse, String telephone, String patient,
                              String modePaiement, int total, Integer fraisLivraison, boolean ordonnanceRequise,
                              OrdonnanceJointeDto ordonnance, List<String> nonPrescrits, String codeRemise,
                              String motif, Instant creeLe, Instant majLe, Instant accepteeLe, Instant payeeLe,
                              Instant termineeLe, List<LigneDto> lignes, List<PaiementDto> paiements,
                              Integer delaiImportJours) { }
}
