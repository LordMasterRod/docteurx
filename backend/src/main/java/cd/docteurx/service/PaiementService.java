package cd.docteurx.service;

import cd.docteurx.domain.Commande;
import cd.docteurx.domain.Paiement;
import cd.docteurx.domain.Paiement.Statut;
import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.CommandeRepository;
import cd.docteurx.repository.PaiementRepository;
import cd.docteurx.service.paiement.PasserellePaiement;
import cd.docteurx.service.paiement.PasserellePaiement.Etat;
import cd.docteurx.service.paiement.PasserelleFlexPay;
import cd.docteurx.service.paiement.PasserelleTest;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.PharmacieDtos.PaiementDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;

/**
 * Paiements Mobile Money des commandes.
 * <ul>
 *   <li>Le patient paie une commande acceptée par le pharmacien (statut a_payer).</li>
 *   <li>L'agrégateur envoie l'invite sur son téléphone ; le résultat est vérifié auprès de l'agrégateur
 *       (rappel reçu, ou interrogation toutes les 10 s), jamais pris sur la seule foi d'un rappel.</li>
 *   <li>Sans réponse en 10 minutes, la demande expire et le patient peut recommencer.</li>
 *   <li>Commande annulée après paiement : le paiement passe « à rembourser » et les administrateurs sont prévenus.</li>
 * </ul>
 * PAIEMENT_FOURNISSEUR : test (par défaut, aucun argent réel) ou aucun (paiement à la remise seulement).
 */
@Service
public class PaiementService {

    private static final Logger LOG = LoggerFactory.getLogger(PaiementService.class);
    public static final Set<String> OPERATEURS = Set.of("mpesa", "orange", "airtel", "afrimoney");
    private static final Map<String, String> LIBELLES = Map.of(
            "mpesa", "M-Pesa", "orange", "Orange Money", "airtel", "Airtel Money", "afrimoney", "Afrimoney");
    private static final Duration EXPIRATION = Duration.ofMinutes(10);

    private final PaiementRepository paiements;
    private final CommandeRepository commandes;
    private final NotificationService notifications;
    private final AuditService audit;
    private final PasserellePaiement passerelle;
    private final SecureRandom aleatoire = new SecureRandom();

    public PaiementService(PaiementRepository paiements, CommandeRepository commandes, NotificationService notifications,
                           AuditService audit, @Value("${docteurx.paiement.fournisseur:test}") String fournisseur,
                           @Value("${docteurx.paiement.flexpay.url:}") String flexpayUrl,
                           @Value("${docteurx.paiement.flexpay.url-verification:}") String flexpayUrlVerification,
                           @Value("${docteurx.paiement.flexpay.marchand:}") String flexpayMarchand,
                           @Value("${docteurx.paiement.flexpay.jeton:}") String flexpayJeton,
                           @Value("${docteurx.paiement.url-rappel:}") String urlRappel,
                           @Value("${docteurx.paiement.devise:CDF}") String devise) {
        this.paiements = paiements;
        this.commandes = commandes;
        this.notifications = notifications;
        this.audit = audit;
        this.passerelle = switch (fournisseur == null ? "" : fournisseur.trim().toLowerCase()) {
            case "test" -> new PasserelleTest();
            case "flexpay" -> {
                var cfg = new PasserelleFlexPay.Config(flexpayUrl, flexpayUrlVerification, flexpayMarchand, flexpayJeton, urlRappel, devise);
                if (!cfg.complete()) {
                    LOG.error("FlexPay choisi mais incomplet : renseignez FLEXPAY_URL, FLEXPAY_MERCHANT, FLEXPAY_TOKEN et PAIEMENT_URL_RAPPEL. Mobile Money désactivé.");
                    yield null;
                }
                LOG.info("Paiement Mobile Money par FlexPay ({}), rappel sur {}", flexpayUrl, urlRappel);
                yield new PasserelleFlexPay(cfg);
            }
            case "aucun", "" -> null;
            default -> {
                LOG.warn("Agrégateur de paiement « {} » non intégré : Mobile Money désactivé (paiement à la remise seulement).", fournisseur);
                yield null;
            }
        };
    }

    /** Mobile Money proposé aux patients. */
    public boolean mobileDisponible() { return passerelle != null; }

    /** test, ou le code de l'agrégateur réel ; null si désactivé. */
    public String fournisseur() { return passerelle == null ? null : passerelle.code(); }

    public static String libelle(String operateur) { return LIBELLES.getOrDefault(operateur, operateur); }

    @Transactional
    public PaiementDto payer(Utilisateur patient, Long commandeId, String operateur, String telephoneBrut) {
        if (passerelle == null) throw ApiException.conflit("Le paiement Mobile Money n'est pas encore disponible : payez à la remise.");
        Commande c = commandes.findById(commandeId).filter(x -> x.getPatient().getId().equals(patient.getId()))
                .orElseThrow(() -> ApiException.introuvable("Commande"));
        if (!"a_payer".equals(c.getStatut()))
            throw ApiException.conflit("Cette commande n'attend pas de paiement.");
        if (operateur == null || !OPERATEURS.contains(operateur))
            throw ApiException.requeteInvalide("Choisissez votre opérateur : M-Pesa, Orange Money, Airtel Money ou Afrimoney.");
        String telephone = AuthService.telephoneObligatoire(telephoneBrut);
        for (Paiement p : paiements.findByCommandeIdOrderByIdDesc(c.getId()))
            if (p.getStatut() == Statut.EN_ATTENTE)
                throw ApiException.conflit("Un paiement est déjà en cours : validez-le sur votre téléphone ou attendez son expiration.");
        byte[] o = new byte[6];
        aleatoire.nextBytes(o);
        String reference = "DX-" + c.getId() + "-" + HexFormat.of().formatHex(o).toUpperCase();
        Paiement p = paiements.save(new Paiement(c, c.getTotal(), operateur, telephone, passerelle.code(), reference));
        PasserellePaiement.Initiation init;
        try {
            init = passerelle.initier(p);
        } catch (RuntimeException e) {
            LOG.error("Échec de l'appel à l'agrégateur pour {}", reference, e);
            init = new PasserellePaiement.Initiation(false, null, "Service de paiement injoignable. Réessayez dans un instant.");
        }
        if (init.referenceFournisseur() != null) p.setReferenceFournisseur(init.referenceFournisseur());
        if (!init.acceptee()) p.finir(Statut.ECHOUE, init.message());
        audit.noter(patient, "paiement_initie", "commande", c.getId(), libelle(operateur) + " · " + c.getTotal() + " FC · " + reference);
        signaler(c);
        return PaiementDto.de(p);
    }

    /** Mode test uniquement : simule la réponse du client sur son téléphone. */
    @Transactional
    public PaiementDto simuler(Utilisateur patient, Long paiementId, boolean accepte) {
        if (!(passerelle instanceof PasserelleTest test)) throw ApiException.introuvable("Simulation");
        Paiement p = paiements.findById(paiementId)
                .filter(x -> x.getCommande().getPatient().getId().equals(patient.getId()))
                .orElseThrow(() -> ApiException.introuvable("Paiement"));
        if (p.getStatut() != Statut.EN_ATTENTE) throw ApiException.conflit("Ce paiement n'est plus en attente.");
        test.simuler(p.getReferenceFournisseur(), accepte);
        verifier(p);
        return PaiementDto.de(p);
    }

    /**
     * Rappel de l'agrégateur. Le contenu n'est pas cru sur parole : on relit l'état auprès de l'agrégateur.
     */
    @Transactional
    public void rappel(String reference) {
        if (reference == null || reference.isBlank()) return;
        String r = reference.trim();
        paiements.findByReference(r).or(() -> paiements.findByReferenceFournisseur(r))
                .ifPresent(p -> { if (p.getStatut() == Statut.EN_ATTENTE) verifier(p); });
    }

    /** Interroge l'agrégateur pour les paiements en attente ; expire les demandes trop anciennes. */
    @Scheduled(fixedDelay = 10_000, initialDelay = 20_000)
    @Transactional
    public void suivre() {
        if (passerelle == null) return;
        for (Paiement p : paiements.findByStatutAndCreeLeBefore(Statut.EN_ATTENTE, Instant.now())) {
            if (!p.getFournisseur().equals(passerelle.code())) continue;
            verifier(p);
            if (p.getStatut() == Statut.EN_ATTENTE && p.getCreeLe().isBefore(Instant.now().minus(EXPIRATION))) {
                p.finir(Statut.ECHOUE, "Demande expirée : aucune validation sur le téléphone en 10 minutes.");
                apresEchec(p);
            }
        }
    }

    /** Commande annulée après paiement : le paiement réussi passe « à rembourser ». */
    @Transactional
    public void aRembourser(Commande c, String motif) {
        for (Paiement p : paiements.findByCommandeIdOrderByIdDesc(c.getId())) {
            if (p.getStatut() == Statut.EN_ATTENTE) p.finir(Statut.ECHOUE, "Commande annulée.");
            if (p.getStatut() == Statut.REUSSI) {
                p.finir(Statut.A_REMBOURSER, motif);
                notifications.notifierAdmins(NotificationService.COMMANDE, "Remboursement à effectuer",
                        "Commande n° " + c.getId() + " annulée après paiement : " + p.getMontant() + " FC à rembourser au "
                                + p.getTelephone() + " (" + libelle(p.getOperateur()) + ", réf. " + p.getReference() + ").",
                        "utilisateurs.html?id=" + c.getPatient().getId(), c.getId());
            }
        }
    }

    @Transactional(readOnly = true)
    public java.util.List<PaiementDto> deLaCommande(Long commandeId) {
        return paiements.findByCommandeIdOrderByIdDesc(commandeId).stream().map(PaiementDto::de).toList();
    }

    /* ─────────── interne ─────────── */

    private void verifier(Paiement p) {
        PasserellePaiement.Verification v;
        try {
            v = passerelle.verifier(p);
        } catch (RuntimeException e) {
            LOG.warn("Vérification impossible pour {} : {}", p.getReference(), e.getMessage());
            return;
        }
        if (v.etat() == Etat.REUSSI) {
            p.finir(Statut.REUSSI, v.message());
            Commande c = p.getCommande();
            if ("a_payer".equals(c.getStatut())) {
                c.payee();
                c.passer("en_preparation");
                notifications.notifier(c.getPatient(), NotificationService.COMMANDE, "Paiement reçu · commande n° " + c.getId(),
                        p.getMontant() + " FC payés par " + libelle(p.getOperateur()) + ". " + c.getOfficine().getNom() + " prépare votre commande.",
                        "pharmacie.html?commande=" + c.getId(), c.getId());
                notifications.notifier(c.getOfficine().getPharmacien(), NotificationService.COMMANDE, "Commande n° " + c.getId() + " payée",
                        "Paiement de " + p.getMontant() + " FC confirmé : préparez la commande.", "officine.html?id=" + c.getId(), c.getId());
                audit.noter(c.getPatient(), "paiement_reussi", "commande", c.getId(), p.getReference());
            } else {
                // Payée alors que la commande a été annulée entre-temps : à rembourser.
                aRembourser(c, "Paiement reçu après l'annulation de la commande.");
            }
            signaler(c);
        } else if (v.etat() == Etat.ECHOUE) {
            p.finir(Statut.ECHOUE, v.message());
            apresEchec(p);
        }
    }

    private void apresEchec(Paiement p) {
        Commande c = p.getCommande();
        notifications.notifier(c.getPatient(), NotificationService.COMMANDE, "Paiement non abouti · commande n° " + c.getId(),
                (p.getMessage() == null ? "Le paiement n'a pas été confirmé." : p.getMessage()) + " Vous pouvez réessayer.",
                "pharmacie.html?commande=" + c.getId(), c.getId());
        signaler(c);
    }

    private void signaler(Commande c) {
        Map<String, Object> d = Map.of("commandeId", c.getId(), "statut", c.getStatut());
        notifications.signaler(c.getPatient(), "commande", d);
        if (c.getOfficine() != null) notifications.signaler(c.getOfficine().getPharmacien(), "commande", d);
    }

    static boolean estPharmacien(Utilisateur u) { return u.getRole() == Role.PHARMACIEN; }
}
