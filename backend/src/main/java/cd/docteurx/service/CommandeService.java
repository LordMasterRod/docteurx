package cd.docteurx.service;

import cd.docteurx.domain.*;
import cd.docteurx.repository.*;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.PharmacieDtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.*;

/**
 * Commandes en pharmacie : le patient commande à une officine, le pharmacien vérifie le stock et
 * l'ordonnance (code de vérification), accepte ou refuse, prépare, livre ou fait retirer.
 * La remise exige le code à 4 chiffres connu du seul patient.
 */
@Service
public class CommandeService {

    private static final Set<String> A_TRAITER = Set.of("a_confirmer");
    private static final Set<String> EN_COURS = Set.of("a_payer", "en_preparation", "en_livraison", "prete");
    private static final Set<String> ANNULABLES_PATIENT = Set.of("a_confirmer", "a_payer");
    private static final Set<String> ANNULABLES_PHARMACIEN = Set.of("a_payer", "en_preparation", "en_livraison", "prete");

    private final CommandeRepository commandes;
    private final OfficineRepository officines;
    private final OffreRepository offres;
    private final MedicamentRepository medicaments;
    private final OrdonnanceRepository ordonnances;
    private final OfficineService officineService;
    private final PaiementService paiements;
    private final NotificationService notifications;
    private final AuditService audit;
    private final MouvementStockService mouvements;
    private final SecureRandom aleatoire = new SecureRandom();
    /** Codes de remise erronés par commande (5 essais par quart d'heure). */
    private final Map<Long, java.util.Deque<java.time.Instant>> codesFaux = new java.util.concurrent.ConcurrentHashMap<>();

    public CommandeService(CommandeRepository commandes, OfficineRepository officines, OffreRepository offres,
                           MedicamentRepository medicaments, OrdonnanceRepository ordonnances,
                           OfficineService officineService, PaiementService paiements,
                           NotificationService notifications, AuditService audit, MouvementStockService mouvements) {
        this.mouvements = mouvements;
        this.commandes = commandes;
        this.officines = officines;
        this.offres = offres;
        this.medicaments = medicaments;
        this.ordonnances = ordonnances;
        this.officineService = officineService;
        this.paiements = paiements;
        this.notifications = notifications;
        this.audit = audit;
    }

    /* ─────────── Patient ─────────── */

    @Transactional
    public CommandeDto commander(Utilisateur patient, CommandeRequete r) {
        if (r.officineId() == null) throw ApiException.requeteInvalide("Choisissez une pharmacie.");
        Officine o = officines.findById(r.officineId()).filter(Officine::disponible)
                .orElseThrow(() -> ApiException.conflit("Cette pharmacie ne prend pas de commande pour le moment."));
        Map<Long, Integer> panier = OfficineService.panier(r.lignes());
        String mode = "retrait".equals(r.mode()) ? "retrait" : "livraison";
        if ("livraison".equals(mode) && !o.isLivraison())
            throw ApiException.requeteInvalide(o.getNom() + " ne livre pas : choisissez le retrait à l'officine.");
        String adresse = r.adresse() == null || r.adresse().isBlank() ? null : r.adresse().trim();
        if ("livraison".equals(mode) && (adresse == null || adresse.length() < 5))
            throw ApiException.requeteInvalide("Indiquez l'adresse de livraison (avenue, numéro, quartier, repère).");
        if (adresse != null && adresse.length() > 300) throw ApiException.requeteInvalide("Adresse trop longue.");
        String telephone = AuthService.telephoneOptionnel(r.telephone());
        if (telephone == null) telephone = patient.getTelephone();
        if (telephone == null) throw ApiException.requeteInvalide("Indiquez un numéro de téléphone pour la pharmacie.");
        String modePaiement = "mobile_money".equals(r.modePaiement()) ? "mobile_money" : "especes";
        if ("mobile_money".equals(modePaiement) && !paiements.mobileDisponible())
            throw ApiException.requeteInvalide("Le paiement Mobile Money n'est pas encore disponible : choisissez le paiement à la remise.");

        Commande c = new Commande(patient, o, mode, "livraison".equals(mode) ? adresse : null, telephone, modePaiement, code());
        for (var e : panier.entrySet()) {
            Offre x = offres.findByOfficineIdAndMedicamentId(o.getId(), e.getKey())
                    .orElseThrow(() -> ApiException.conflit(medicaments.findById(e.getKey()).map(Medicament::getNom).orElse("Un médicament")
                            + " n'est pas proposé par " + o.getNom() + "."));
            if (x.getMedicament().estArchive())
                throw ApiException.conflit(x.getMedicament().getNom() + " n'est plus vendu par " + o.getNom() + ".");
            if (x.getStock() >= e.getValue()) c.ajouter(x.getMedicament(), e.getValue(), x.getPrix());
            else if (x.estImportation()) c.ajouterImportation(x.getMedicament(), e.getValue(), x.getPrix(), x.getDelaiImportJours());
            else throw ApiException.conflit(x.getMedicament().getNom() + " : " + x.getStock() + " en stock chez " + o.getNom() + ".");
        }
        if (c.isOrdonnanceRequise()) {
            if (r.ordonnanceId() == null)
                throw ApiException.requeteInvalide("Votre panier contient un médicament sur ordonnance : joignez une ordonnance validée par un médecin.");
            Ordonnance ord = ordonnances.findById(r.ordonnanceId())
                    .filter(x -> x.getPatient() != null && x.getPatient().getId().equals(patient.getId()))
                    .orElseThrow(() -> ApiException.introuvable("Ordonnance"));
            if (!ord.valablePourDelivrance())
                throw ApiException.conflit(ord.getDelivreeLe() != null ? "Cette ordonnance a déjà été délivrée."
                        : "Cette ordonnance n'est pas encore validée par un médecin.");
            c.setOrdonnance(ord);
        }
        if ("livraison".equals(mode)) c.ajouterLivraison(o.getFraisLivraison());
        c = commandes.save(c);
        audit.noter(patient, "commande_passee", "commande", c.getId(), o.getNom() + " · " + c.getLignes().size()
                + " article(s) · " + c.getTotal() + " FC · " + ("livraison".equals(mode) ? "livraison" : "retrait")
                + ("mobile_money".equals(modePaiement) ? " · Mobile Money" : " · paiement à la remise"));
        notifications.notifier(o.getPharmacien(), NotificationService.COMMANDE, "Nouvelle commande n° " + c.getId(),
                patient.getNom() + " · " + c.getLignes().size() + " article(s) · " + c.getTotal() + " FC"
                        + (c.isOrdonnanceRequise() ? " · ordonnance à vérifier" : "") + ("livraison".equals(mode) ? " · livraison" : " · retrait"),
                "officine.html?id=" + c.getId(), c.getId());
        notifications.notifier(patient, NotificationService.COMMANDE, "Commande n° " + c.getId() + " envoyée",
                o.getNom() + " vérifie la disponibilité" + (c.isOrdonnanceRequise() ? " et votre ordonnance" : "")
                        + ". Vous serez prévenu dès sa réponse.", "pharmacie.html?commande=" + c.getId(), c.getId());
        signaler(c);
        return dto(c, patient);
    }

    @Transactional(readOnly = true)
    public List<CommandeDto> miennes(Utilisateur patient) {
        return commandes.findByPatientIdOrderByCreeLeDesc(patient.getId()).stream().map(c -> dto(c, patient)).toList();
    }

    @Transactional
    public CommandeDto annulerParPatient(Utilisateur patient, Long id, MotifRequete r) {
        Commande c = duPatient(patient, id);
        if (!ANNULABLES_PATIENT.contains(c.getStatut()))
            throw ApiException.conflit("Cette commande ne peut plus être annulée : contactez la pharmacie.");
        annuler(c, r == null || r.motif() == null || r.motif().isBlank() ? "Annulée par le patient." : r.motif().trim());
        audit.noter(patient, "commande_annulee", "commande", c.getId(), "Par le patient · " + c.getMotif());
        notifications.notifier(c.getOfficine().getPharmacien(), NotificationService.COMMANDE, "Commande n° " + c.getId() + " annulée",
                "Le patient a annulé sa commande.", "officine.html?id=" + c.getId(), c.getId());
        signaler(c);
        return dto(c, patient);
    }

    /** Ordonnances que le patient peut joindre à une commande (validées, pas encore délivrées). */
    @Transactional(readOnly = true)
    public List<OrdonnanceJointeDto> ordonnancesUtilisables(Utilisateur patient) {
        return ordonnances.findByPatientIdOrderByCreeLeDesc(patient.getId()).stream()
                .filter(Ordonnance::valablePourDelivrance).map(OrdonnanceJointeDto::de).toList();
    }

    /* ─────────── Pharmacien ─────────── */

    /** filtre : a_traiter (défaut), en_cours ou terminees. */
    @Transactional(readOnly = true)
    public List<CommandeDto> deLOfficine(Utilisateur pharmacien, String filtre) {
        Officine o = officineService.de(pharmacien);
        return commandes.findByOfficineIdOrderByCreeLeDesc(o.getId()).stream()
                .filter(c -> switch (filtre == null ? "a_traiter" : filtre) {
                    case "en_cours" -> EN_COURS.contains(c.getStatut());
                    case "terminees" -> !A_TRAITER.contains(c.getStatut()) && !EN_COURS.contains(c.getStatut());
                    case "toutes" -> true;
                    default -> A_TRAITER.contains(c.getStatut());
                })
                .map(c -> dto(c, pharmacien)).toList();
    }

    @Transactional(readOnly = true)
    public CommandeDto detailPharmacien(Utilisateur pharmacien, Long id) {
        Commande c = deLOfficine(pharmacien, id);
        if (c.getOrdonnance() != null)
            audit.noterUneFois(pharmacien, "ordonnance_controlee", "ordonnance", c.getOrdonnance().getId(),
                    "Commande n° " + c.getId() + " · " + c.getPatient().getNom(), Duration.ofMinutes(30));
        return dto(c, pharmacien);
    }

    /** Stock et ordonnance vérifiés : le stock est réservé, l'ordonnance marquée délivrée. */
    @Transactional
    public CommandeDto accepter(Utilisateur pharmacien, Long id) {
        Commande c = deLOfficine(pharmacien, id);
        if (!"a_confirmer".equals(c.getStatut())) throw ApiException.conflit("Cette commande a déjà été traitée.");
        Ordonnance ord = c.getOrdonnance();
        if (ord != null && !ord.valablePourDelivrance())
            throw ApiException.conflit("L'ordonnance jointe n'est plus valable (déjà délivrée ailleurs) : refusez la commande avec ce motif.");
        for (LigneCommande l : c.getLignes()) {
            Offre x = offres.findByOfficineIdAndMedicamentId(c.getOfficine().getId(), l.getMedicament().getId())
                    .orElseThrow(() -> ApiException.conflit(l.getMedicament().getNom() + " n'est plus référencé : mettez votre stock à jour ou refusez."));
            if (!l.estImportee() && x.getStock() < l.getQuantite())
                throw ApiException.conflit(l.getMedicament().getNom() + " : stock insuffisant (" + x.getStock() + "). Mettez votre stock à jour ou refusez.");
        }
        for (LigneCommande l : c.getLignes()) if (!l.estImportee())
            offres.findByOfficineIdAndMedicamentId(c.getOfficine().getId(), l.getMedicament().getId()).ifPresent(x -> {
                int avant = x.getStock();
                x.retirer(l.getQuantite());
                mouvements.noter(x, MouvementStock.VENTE, x.getStock() - avant, "Commande n° " + c.getId(), pharmacien, c.getId());
            });
        if (ord != null) ord.delivrer(c.getOfficine());
        boolean mobile = "mobile_money".equals(c.getModePaiement());
        c.passer(mobile ? "a_payer" : "en_preparation");
        audit.noter(pharmacien, "commande_acceptee", "commande", c.getId(),
                c.getPatient().getNom() + (ord != null ? " · ordonnance " + ord.getCodeVerification() + " délivrée" : ""));
        notifications.notifier(c.getPatient(), NotificationService.COMMANDE, "Commande n° " + c.getId() + " acceptée",
                mobile ? c.getOfficine().getNom() + " a confirmé votre commande. Payez " + c.getTotal() + " FC par Mobile Money pour lancer la préparation."
                        : c.getOfficine().getNom() + " prépare votre commande. Vous paierez " + c.getTotal() + " FC à la remise.",
                "pharmacie.html?commande=" + c.getId(), c.getId());
        signaler(c);
        return dto(c, pharmacien);
    }

    @Transactional
    public CommandeDto refuser(Utilisateur pharmacien, Long id, MotifRequete r) {
        Commande c = deLOfficine(pharmacien, id);
        if (!"a_confirmer".equals(c.getStatut())) throw ApiException.conflit("Cette commande a déjà été traitée.");
        String motif = motif(r);
        c.setMotif(motif);
        c.passer("refusee");
        audit.noter(pharmacien, "commande_refusee", "commande", c.getId(), c.getPatient().getNom() + " · " + motif);
        notifications.notifier(c.getPatient(), NotificationService.COMMANDE, "Commande n° " + c.getId() + " refusée",
                c.getOfficine().getNom() + " : " + motif, "pharmacie.html?commande=" + c.getId(), c.getId());
        signaler(c);
        return dto(c, pharmacien);
    }

    /** Annulation après acceptation (rupture, patient injoignable…) : stock remis, paiement à rembourser. */
    @Transactional
    public CommandeDto annulerParPharmacien(Utilisateur pharmacien, Long id, MotifRequete r) {
        Commande c = deLOfficine(pharmacien, id);
        if (!ANNULABLES_PHARMACIEN.contains(c.getStatut())) throw ApiException.conflit("Cette commande ne peut pas être annulée.");
        String motif = motif(r);
        annuler(c, motif);
        audit.noter(pharmacien, "commande_annulee", "commande", c.getId(), motif);
        notifications.notifier(c.getPatient(), NotificationService.COMMANDE, "Commande n° " + c.getId() + " annulée par la pharmacie",
                motif + (c.getPayeeLe() != null ? " Votre paiement vous sera remboursé." : ""),
                "pharmacie.html?commande=" + c.getId(), c.getId());
        signaler(c);
        return dto(c, pharmacien);
    }

    /** en_preparation → en_livraison (livraison) ou prete (retrait). */
    @Transactional
    public CommandeDto expedier(Utilisateur pharmacien, Long id) {
        Commande c = deLOfficine(pharmacien, id);
        if (!"en_preparation".equals(c.getStatut())) throw ApiException.conflit("La commande n'est pas en préparation.");
        boolean livraison = "livraison".equals(c.getMode());
        c.passer(livraison ? "en_livraison" : "prete");
        notifications.notifier(c.getPatient(), NotificationService.COMMANDE,
                livraison ? "Commande n° " + c.getId() + " en livraison" : "Commande n° " + c.getId() + " prête",
                (livraison ? "Le livreur est en route vers " + c.getAdresse() + "." : "Retirez-la à " + c.getOfficine().getNom() + ", " + c.getOfficine().getAdresse() + ".")
                        + " Donnez le code de remise " + c.getCodeRemise() + " à la remise" + ("especes".equals(c.getModePaiement()) ? " et payez " + c.getTotal() + " FC." : "."),
                "pharmacie.html?commande=" + c.getId(), c.getId());
        signaler(c);
        return dto(c, pharmacien);
    }

    /** Remise au patient : le code à 4 chiffres prouve que c'est bien lui (ou la personne qu'il a mandatée). */
    @Transactional
    public CommandeDto remettre(Utilisateur pharmacien, Long id, RemiseRequete r) {
        Commande c = deLOfficine(pharmacien, id);
        if (!"en_livraison".equals(c.getStatut()) && !"prete".equals(c.getStatut()))
            throw ApiException.conflit("La commande n'est pas prête à être remise.");
        String code = r == null || r.code() == null ? "" : r.code().trim();
        java.util.Deque<java.time.Instant> essais = codesFaux.computeIfAbsent(c.getId(), k -> new java.util.ArrayDeque<>());
        synchronized (essais) {
            while (!essais.isEmpty() && essais.peekFirst().isBefore(java.time.Instant.now().minus(Duration.ofMinutes(15)))) essais.pollFirst();
            if (essais.size() >= 5)
                throw new ApiException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,
                        "Trop de codes incorrects pour cette commande : réessayez dans 15 minutes avec le code affiché chez le patient.");
            if (!code.equals(c.getCodeRemise())) {
                essais.addLast(java.time.Instant.now());
                audit.noterHorsTransaction(pharmacien, "remise_code_faux", "commande", c.getId(), "Essai " + essais.size() + " sur 5");
                throw ApiException.requeteInvalide("Code de remise incorrect : demandez au patient le code affiché dans son application.");
            }
            codesFaux.remove(c.getId());
        }
        if ("especes".equals(c.getModePaiement()) && c.getPayeeLe() == null) c.payee();
        c.passer("en_livraison".equals(c.getStatut()) ? "livree" : "retiree");
        audit.noter(pharmacien, "commande_remise", "commande", c.getId(), c.getPatient().getNom());
        notifications.notifier(c.getPatient(), NotificationService.COMMANDE, "Commande n° " + c.getId() + " remise",
                "Merci. Suivez la posologie indiquée sur l'ordonnance ; en cas de doute, écrivez à un médecin.",
                "pharmacie.html?commande=" + c.getId(), c.getId());
        signaler(c);
        return dto(c, pharmacien);
    }

    /** Vérification d'une ordonnance par son code (saisi ou scanné), au comptoir. */
    @Transactional(readOnly = true)
    public OrdonnanceJointeDto verifierOrdonnance(Utilisateur pharmacien, String code) {
        String c = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (c.length() == 8 && !c.contains("-")) c = c.substring(0, 4) + "-" + c.substring(4);
        Ordonnance o = ordonnances.findByCodeVerificationIgnoreCase(c)
                .orElseThrow(() -> ApiException.introuvable("Ordonnance avec ce code"));
        audit.noterHorsTransaction(pharmacien, "ordonnance_verifiee", "ordonnance", o.getId(), "Code " + c);
        return OrdonnanceJointeDto.de(o);
    }

    /* ─────────── interne ─────────── */

    private void annuler(Commande c, String motif) {
        boolean reserve = !"a_confirmer".equals(c.getStatut());
        if (reserve) {
            for (LigneCommande l : c.getLignes()) if (!l.estImportee())
                offres.findByOfficineIdAndMedicamentId(c.getOfficine().getId(), l.getMedicament().getId()).ifPresent(x -> {
                    x.remettre(l.getQuantite());
                    mouvements.noter(x, MouvementStock.RETOUR, l.getQuantite(), "Commande n° " + c.getId() + " annulée", null, c.getId());
                });
            Officine par = c.getOrdonnance() == null ? null : c.getOrdonnance().getDelivreePar();
            if (par != null && par.getId().equals(c.getOfficine().getId()))
                c.getOrdonnance().annulerDelivrance();
        }
        c.setMotif(motif);
        c.passer("annulee");
        paiements.aRembourser(c, motif);
    }

    private Commande duPatient(Utilisateur patient, Long id) {
        return commandes.findById(id).filter(c -> c.getPatient().getId().equals(patient.getId()) && c.getOfficine() != null)
                .orElseThrow(() -> ApiException.introuvable("Commande"));
    }

    private Commande deLOfficine(Utilisateur pharmacien, Long id) {
        Officine o = officineService.de(pharmacien);
        return commandes.findById(id).filter(c -> c.getOfficine() != null && c.getOfficine().getId().equals(o.getId()))
                .orElseThrow(() -> ApiException.introuvable("Commande"));
    }

    private String code() { return String.format("%04d", aleatoire.nextInt(10_000)); }

    private static String motif(MotifRequete r) {
        String m = r == null || r.motif() == null ? "" : r.motif().trim();
        if (m.length() < 5) throw ApiException.requeteInvalide("Indiquez le motif (au moins 5 caractères) : il est envoyé au patient.");
        if (m.length() > 500) throw ApiException.requeteInvalide("Le motif fait au plus 500 caractères.");
        return m.endsWith(".") ? m : m + ".";
    }

    private void signaler(Commande c) {
        Map<String, Object> d = Map.of("commandeId", c.getId(), "statut", c.getStatut());
        notifications.signaler(c.getPatient(), "commande", d);
        if (c.getOfficine() != null) notifications.signaler(c.getOfficine().getPharmacien(), "commande", d);
    }

    /** Médicaments sur ordonnance dont le nom n'apparaît pas dans le texte de l'ordonnance jointe. */
    private static List<String> nonPrescrits(Commande c) {
        if (c.getOrdonnance() == null) return List.of();
        String texte = String.join(" ", c.getOrdonnance().getMedicaments()).toLowerCase(Locale.ROOT);
        List<String> l = new ArrayList<>();
        for (LigneCommande x : c.getLignes()) {
            if (!x.getMedicament().isSurOrdonnance()) continue;
            String premier = x.getMedicament().getNom().split("\\s+")[0].toLowerCase(Locale.ROOT);
            if (!texte.contains(premier)) l.add(x.getMedicament().getNom());
        }
        return l;
    }

    CommandeDto dto(Commande c, Utilisateur vu) {
        boolean patient = vu.getRole() == Role.PATIENT;
        Officine o = c.getOfficine();
        return new CommandeDto(c.getId(), c.getStatut(), o == null ? null : o.getId(),
                o == null ? null : o.getNom(), o == null ? null : o.getAdresse() + ", " + o.getCommune(),
                o == null ? null : o.getTelephone(), c.getMode(), c.getAdresse(), c.getTelephone(),
                patient ? null : c.getPatient().getNom(), c.getModePaiement(), c.getTotal(), c.getFraisLivraison(),
                c.isOrdonnanceRequise(), c.getOrdonnance() == null ? null : OrdonnanceJointeDto.de(c.getOrdonnance()),
                patient ? List.of() : nonPrescrits(c), patient ? c.getCodeRemise() : null, c.getMotif(),
                c.getCreeLe(), c.getMajLe(), c.getAccepteeLe(), c.getPayeeLe(), c.getTermineeLe(),
                c.getLignes().stream().map(l -> new LigneDto(l.getMedicament().getId(), l.getMedicament().getNom(), l.getQuantite(),
                        l.getPrixUnitaire(), l.getMedicament().isSurOrdonnance(), l.getImportJours())).toList(),
                paiements.deLaCommande(c.getId()), c.getDelaiImportJours());
    }
}
