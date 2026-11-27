package cd.docteurx.service;

import cd.docteurx.domain.Ordonnance;
import cd.docteurx.domain.PieceJointe;
import cd.docteurx.domain.Role;
import cd.docteurx.domain.StatutOrdonnance;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.DossierPatientRepository;
import cd.docteurx.repository.OrdonnanceRepository;
import cd.docteurx.repository.PieceJointeRepository;
import cd.docteurx.repository.UtilisateurRepository;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.OrdonnanceDtos.AjustementRequete;
import cd.docteurx.web.dto.OrdonnanceDtos.NouvelleOrdonnanceRequete;
import cd.docteurx.web.dto.OrdonnanceDtos.OrdonnanceDto;
import cd.docteurx.web.dto.OrdonnanceDtos.PhotoDto;
import cd.docteurx.web.dto.OrdonnanceDtos.PhotoRequete;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Pré-diagnostics envoyés par les patients, photos jointes et décisions des médecins. */
@Service
public class OrdonnanceService {

    private static final Set<String> TYPES_IMAGE = Set.of("image/jpeg", "image/png", "image/webp");
    private static final int TAILLE_MAX_PHOTO = 3 * 1024 * 1024;
    private static final int PHOTOS_MAX = 3;

    private final OrdonnanceRepository ordonnances;
    private final DossierPatientRepository dossiers;
    private final PieceJointeRepository pieces;
    private final UtilisateurRepository utilisateurs;
    private final NotificationService notifications;
    private final AuditService audit;

    public OrdonnanceService(OrdonnanceRepository ordonnances, DossierPatientRepository dossiers,
                             PieceJointeRepository pieces, UtilisateurRepository utilisateurs,
                             NotificationService notifications, AuditService audit) {
        this.audit = audit;
        this.ordonnances = ordonnances;
        this.dossiers = dossiers;
        this.pieces = pieces;
        this.utilisateurs = utilisateurs;
        this.notifications = notifications;
    }

    /** Forum médecins, filtrable par statut et par texte. */
    @Transactional(readOnly = true)
    public List<OrdonnanceDto> lister(String statut, String recherche) {
        StatutOrdonnance filtre = (statut == null || statut.isBlank() || statut.equals("tous"))
                ? null : StatutOrdonnance.depuisCode(statut);
        String q = recherche == null ? "" : recherche.trim().toLowerCase(Locale.ROOT);
        return avecPhotos(ordonnances.findAllByOrderByCreeLeDesc().stream()
                .filter(o -> filtre == null || o.getStatut() == filtre)
                .filter(o -> q.isEmpty() || (o.getPatientNom() + " " + o.getMotif() + " " + o.getSpecialite())
                        .toLowerCase(Locale.ROOT).contains(q))
                .toList());
    }

    @Transactional(readOnly = true)
    public List<OrdonnanceDto> duPatient(Utilisateur patient) {
        return avecPhotos(ordonnances.findByPatientIdOrderByCreeLeDesc(patient.getId()));
    }

    @Transactional(readOnly = true)
    public long enAttente() { return ordonnances.countByStatut(StatutOrdonnance.EN_ATTENTE); }

    @Transactional
    public OrdonnanceDto creer(Utilisateur patient, NouvelleOrdonnanceRequete r) {
        if (patient.getConsentementSanteLe() == null)
            throw new ApiException(org.springframework.http.HttpStatus.PRECONDITION_REQUIRED,
                    "Donnez votre consentement au traitement de vos données de santé avant d'envoyer un pré-diagnostic.");
        if (r.specialite() == null || r.specialite().isBlank()) throw ApiException.requeteInvalide("Spécialité manquante.");
        if (r.motif() == null || r.motif().isBlank()) throw ApiException.requeteInvalide("Motif de consultation manquant.");
        // Âge et sexe : indispensables à la prescription (posologie, contre-indications)
        patient.setIdentite(AuthService.dateNaissance(r.dateNaissance(), false), AuthService.sexe(r.sexe(), false));
        if (!patient.identiteComplete())
            throw ApiException.requeteInvalide("Indiquez votre date de naissance et votre sexe : le médecin en a besoin pour prescrire.");
        Ordonnance o = new Ordonnance(patient, patient.getNom(), r.specialite().trim(), r.motif().trim());
        o.setFievre(r.fievre());
        o.setObservations(r.observations() == null || r.observations().isBlank() ? null : r.observations().trim());
        o.setOrientation(r.orientation());
        o.setMedicaments(nettoyer(r.medicaments()));
        Ordonnance enregistree = ordonnances.save(o);
        dossiers.findByUtilisateurId(patient.getId())
                .ifPresent(d -> d.majSuivi(r.motif().split(" — ")[0], "Ordonnance en attente", "amber"));
        notifications.notifierMedecinsActifs(NotificationService.ORDONNANCE,
                "Nouvelle demande · " + enregistree.getSpecialite(),
                patient.getNom() + " : " + NotificationService.extrait(enregistree.getMotif()),
                "forum.html?id=" + enregistree.getId(), enregistree.getId());
        notifications.notifier(patient, NotificationService.ORDONNANCE, "Demande envoyée aux médecins",
                "Votre ordonnance préliminaire attend la relecture d'un médecin. Vous serez prévenu dès sa décision.",
                "home.html", enregistree.getId());
        return OrdonnanceDto.de(enregistree);
    }

    @Transactional
    public OrdonnanceDto valider(Long id, Utilisateur medecin) {
        Ordonnance o = aTraiter(id);
        o.traiter(StatutOrdonnance.VALIDEE, medecin);
        attribuerCode(o);
        suivi(o, "Ordonnance validée");
        audit.noter(medecin, AuditService.ORDONNANCE_VALIDEE, "ordonnance", o.getId(), patientDe(o));
        notifierPatient(o, "Ordonnance validée par " + medecin.getNom(),
                "Votre ordonnance (" + NotificationService.extrait(o.getMotif()) + ") est validée. Vous pouvez la présenter en pharmacie.");
        return dto(o);
    }

    @Transactional
    public OrdonnanceDto ajuster(Long id, Utilisateur medecin, AjustementRequete r) {
        Ordonnance o = aTraiter(id);
        List<String> meds = nettoyer(r.medicaments());
        if (meds.isEmpty()) throw ApiException.requeteInvalide("L'ordonnance ajustée doit contenir au moins un médicament.");
        o.setMedicaments(meds);
        o.setNoteMedecin(r.note() == null || r.note().isBlank() ? null : r.note().trim());
        o.traiter(StatutOrdonnance.MODIFIEE, medecin);
        attribuerCode(o);
        suivi(o, "Ordonnance ajustée");
        audit.noter(medecin, AuditService.ORDONNANCE_AJUSTEE, "ordonnance", o.getId(), patientDe(o));
        notifierPatient(o, "Ordonnance ajustée par " + medecin.getNom(),
                o.getNoteMedecin() == null ? "Le médecin a modifié les médicaments de votre ordonnance."
                        : "Note du médecin : " + NotificationService.extrait(o.getNoteMedecin()));
        return dto(o);
    }

    /* ─────────────── Photos jointes ─────────────── */

    @Transactional
    public PhotoDto ajouterPhoto(Utilisateur patient, Long ordonnanceId, PhotoRequete r) {
        Ordonnance o = ordonnances.findById(ordonnanceId).orElseThrow(() -> ApiException.introuvable("Ordonnance"));
        if (o.getPatient() == null || !o.getPatient().getId().equals(patient.getId()))
            throw ApiException.introuvable("Ordonnance");
        if (o.getStatut() != StatutOrdonnance.EN_ATTENTE)
            throw ApiException.conflit("Cette demande a déjà été traitée : impossible d'ajouter une photo.");
        if (pieces.countByOrdonnanceId(ordonnanceId) >= PHOTOS_MAX)
            throw ApiException.requeteInvalide("Trois photos au maximum par demande.");
        String type = r == null || r.typeMime() == null ? "" : r.typeMime().toLowerCase(Locale.ROOT);
        if (!TYPES_IMAGE.contains(type)) throw ApiException.requeteInvalide("Format accepté : JPEG, PNG ou WebP.");
        byte[] donnees;
        try {
            String b64 = r.donnees() == null ? "" : r.donnees().replaceFirst("^data:[^,]*,", "");
            donnees = Base64.getDecoder().decode(b64);
        } catch (IllegalArgumentException e) {
            throw ApiException.requeteInvalide("Image illisible.");
        }
        if (donnees.length == 0) throw ApiException.requeteInvalide("Image vide.");
        if (donnees.length > TAILLE_MAX_PHOTO) throw ApiException.requeteInvalide("Photo trop lourde (3 Mo au plus).");
        if (!signatureImage(donnees, type)) throw ApiException.requeteInvalide("Le fichier n'est pas une image valide.");
        return new PhotoDto(pieces.save(new PieceJointe(o, type, donnees)).getId());
    }

    /** Photo visible par le patient auteur, les médecins validés et les administrateurs. */
    @Transactional(readOnly = true)
    public PieceJointe photo(Utilisateur u, Long ordonnanceId, Long photoId) {
        PieceJointe p = pieces.findByIdAndOrdonnanceId(photoId, ordonnanceId)
                .orElseThrow(() -> ApiException.introuvable("Photo"));
        Ordonnance o = p.getOrdonnance();
        boolean auteur = o.getPatient() != null && o.getPatient().getId().equals(u.getId());
        boolean soignant = u.getRole() == Role.ADMIN || (u.getRole() == Role.MEDECIN && u.estActif());
        if (!auteur && !soignant) throw ApiException.introuvable("Photo");
        if (!auteur) audit.noterHorsTransaction(u, AuditService.PHOTO_CONSULTEE, "ordonnance", o.getId(), patientDe(o));
        p.getDonnees(); // charge le contenu avant la fin de la transaction
        return p;
    }

    private static final String ALPHABET_CODE = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private final java.security.SecureRandom aleatoire = new java.security.SecureRandom();

    /** Code de vérification « XXXX-XXXX » remis au patient, saisi ou scanné par le pharmacien. */
    public void attribuerCode(Ordonnance o) {
        if (o.getCodeVerification() != null) return;
        String code;
        do {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                if (i == 4) sb.append('-');
                sb.append(ALPHABET_CODE.charAt(aleatoire.nextInt(ALPHABET_CODE.length())));
            }
            code = sb.toString();
        } while (ordonnances.findByCodeVerificationIgnoreCase(code).isPresent());
        o.setCodeVerification(code);
    }

    /** Ordonnances validées avant la v4.4 : code attribué au démarrage. */
    @Transactional
    public int attribuerCodesManquants() {
        var liste = ordonnances.findByCodeVerificationIsNullAndStatutIn(
                java.util.Set.of(StatutOrdonnance.VALIDEE, StatutOrdonnance.MODIFIEE));
        liste.forEach(this::attribuerCode);
        return liste.size();
    }

    private static String patientDe(Ordonnance o) {
        return o.getPatient() != null ? o.getPatient().getNom() : o.getPatientNom();
    }

    private static boolean signatureImage(byte[] d, String type) {
        if (d.length < 12) return false;
        return switch (type) {
            case "image/jpeg" -> (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8;
            case "image/png" -> (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G';
            case "image/webp" -> d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F'
                    && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P';
            default -> false;
        };
    }

    /* ─────────────── Interne ─────────────── */

    private Ordonnance aTraiter(Long id) {
        Ordonnance o = ordonnances.findById(id).orElseThrow(() -> ApiException.introuvable("Ordonnance"));
        if (o.getStatut() != StatutOrdonnance.EN_ATTENTE)
            throw ApiException.conflit("Cette ordonnance a déjà été traitée par " +
                    (o.getMedecin() == null ? "un autre médecin" : o.getMedecin().getNom()) + ".");
        return o;
    }

    private void suivi(Ordonnance o, String statut) {
        if (o.getPatient() != null && o.getPatient().getRole() == Role.PATIENT)
            dossiers.findByUtilisateurId(o.getPatient().getId()).ifPresent(d -> d.majSuivi(null, statut, "green"));
        // La demande est traitée : elle disparaît des notifications non lues des autres soignants.
        for (Utilisateur soignant : utilisateurs.medecinsActifs())
            notifications.marquerReferenceLue(soignant, NotificationService.ORDONNANCE, o.getId());
    }

    private void notifierPatient(Ordonnance ordonnance, String titre, String contenu) {
        if (ordonnance.getPatient() != null && ordonnance.getPatient().getRole() == Role.PATIENT)
            notifications.notifier(ordonnance.getPatient(), NotificationService.ORDONNANCE, titre, contenu,
                    "home.html#ordonnance-" + ordonnance.getId(), ordonnance.getId());
    }

    private OrdonnanceDto dto(Ordonnance o) {
        return avecPhotos(List.of(o)).get(0);
    }

    private List<OrdonnanceDto> avecPhotos(List<Ordonnance> liste) {
        if (liste.isEmpty()) return List.of();
        Map<Long, List<Long>> photos = new HashMap<>();
        for (Object[] ligne : pieces.idsParOrdonnance(liste.stream().map(Ordonnance::getId).toList()))
            photos.computeIfAbsent((Long) ligne[0], k -> new ArrayList<>()).add((Long) ligne[1]);
        return liste.stream().map(o -> OrdonnanceDto.de(o, photos.getOrDefault(o.getId(), List.of()))).toList();
    }

    private static List<String> nettoyer(List<String> lignes) {
        if (lignes == null) return List.of();
        return lignes.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).toList();
    }
}
