package cd.docteurx.service;

import cd.docteurx.domain.Conversation;
import cd.docteurx.domain.Medecin;
import cd.docteurx.domain.MessageChat;
import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.ConversationRepository;
import cd.docteurx.repository.MedecinRepository;
import cd.docteurx.repository.MessageChatRepository;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.ConversationDtos.ConversationDto;
import cd.docteurx.web.dto.ConversationDtos.MessageDto;
import cd.docteurx.web.dto.ConversationDtos.SignalConversationDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/** Messagerie privée patient ↔ médecin validé. */
@Service
public class ConversationService {

    private final ConversationRepository conversations;
    private final MessageChatRepository messages;
    private final MedecinRepository medecins;
    private final NotificationService notificationService;
    private final cd.docteurx.repository.FichierMessageRepository fichiers;

    /** Pièces jointes acceptées : photos et PDF (analyses, comptes rendus), 5 Mo au plus. */
    private static final java.util.Set<String> TYPES_FICHIER = java.util.Set.of("image/jpeg", "image/png", "image/webp", "application/pdf");
    private static final int TAILLE_MAX_FICHIER = 5 * 1024 * 1024;

    public ConversationService(ConversationRepository conversations, MessageChatRepository messages,
                               MedecinRepository medecins, NotificationService notificationService,
                               cd.docteurx.repository.FichierMessageRepository fichiers) {
        this.fichiers = fichiers;
        this.conversations = conversations;
        this.messages = messages;
        this.medecins = medecins;
        this.notificationService = notificationService;
    }

    /**
     * Ancien choix direct d'un médecin : désormais réservé à la reprise d'une conversation déjà existante.
     * Une nouvelle mise en relation passe par une demande de consultation (premier médecin disponible).
     */
    @Transactional
    public ConversationDto ouvrir(Utilisateur patient, Long medecinId) {
        if (medecinId == null) throw ApiException.requeteInvalide("Choisissez un médecin.");
        Medecin choisi = medecins.findById(medecinId).orElseThrow(() -> ApiException.introuvable("Médecin"));
        if (choisi.getUtilisateur() == null || conversations.findByPatientIdAndMedecinId(patient.getId(), choisi.getUtilisateur().getId()).isEmpty())
            throw ApiException.conflit("Le médecin vous est attribué automatiquement : envoyez une demande de consultation, le premier médecin disponible vous répondra.");
        Medecin fiche = medecins.findById(medecinId).orElseThrow(() -> ApiException.introuvable("Médecin"));
        Utilisateur medecin = fiche.getUtilisateur();
        if (medecin == null || medecin.getRole() != Role.MEDECIN || !medecin.estActif())
            throw ApiException.conflit("Ce médecin n'accepte pas de conversation sur la plateforme pour le moment.");
        Conversation conversation = conversations.findByPatientIdAndMedecinId(patient.getId(), medecin.getId())
                .orElseGet(() -> conversations.save(new Conversation(patient, medecin)));
        return dto(conversation, patient);
    }

    @Transactional(readOnly = true)
    public List<ConversationDto> lister(Utilisateur utilisateur) {
        List<Conversation> liste = switch (utilisateur.getRole()) {
            case PATIENT -> conversations.findByPatientIdOrderByDerniereActiviteDesc(utilisateur.getId());
            case MEDECIN -> conversations.findByMedecinIdOrderByDerniereActiviteDesc(utilisateur.getId());
            default -> throw ApiException.interdit();
        };
        return liste.stream().map(c -> dto(c, utilisateur)).toList();
    }

    @Transactional(readOnly = true)
    public ConversationDto une(Utilisateur utilisateur, Long conversationId) {
        return dto(accessible(utilisateur, conversationId), utilisateur);
    }

    /** Lire la conversation marque les messages reçus comme lus et prévient l'expéditeur. */
    @Transactional
    public List<MessageDto> messages(Utilisateur utilisateur, Long conversationId) {
        Conversation conversation = accessible(utilisateur, conversationId);
        int lus = messages.marquerLus(conversation.getId(), utilisateur.getId(), Instant.now());
        notificationService.marquerMessagesLus(utilisateur, conversation.getId());
        if (lus > 0)
            notificationService.signaler(correspondant(conversation, utilisateur), "conversation",
                    new SignalConversationDto(conversation.getId(), "lu"));
        return messages.findByConversationIdOrderByCreeLeAscIdAsc(conversation.getId())
                .stream().map(MessageDto::de).toList();
    }

    @Transactional
    public MessageDto envoyer(Utilisateur expediteur, Long conversationId, String contenu) {
        Conversation conversation = accessible(expediteur, conversationId);
        String texte = contenu == null ? "" : contenu.trim();
        if (texte.isEmpty()) throw ApiException.requeteInvalide("Écrivez un message avant de l'envoyer.");
        if (texte.length() > 4000) throw ApiException.requeteInvalide("Le message ne peut pas dépasser 4 000 caractères.");
        MessageChat message = messages.save(new MessageChat(conversation, expediteur, texte));
        conversation.actualiserActivite(Instant.now());
        Utilisateur destinataire = correspondant(conversation, expediteur);
        boolean versPatient = destinataire.getRole() == Role.PATIENT;
        String nom = expediteur.getNom();
        notificationService.notifierGroupe(destinataire, NotificationService.MESSAGE, conversation.getId(),
                n -> n == 1 ? (versPatient ? "Réponse de " + nom : "Nouveau message de " + nom)
                            : n + " nouveaux messages de " + nom,
                NotificationService.extrait(texte),
                "teleconsultation.html?conversation=" + conversation.getId());
        SignalConversationDto signal = new SignalConversationDto(conversation.getId(), "message");
        notificationService.signaler(destinataire, "conversation", signal);
        notificationService.signaler(expediteur, "conversation", signal);
        return MessageDto.de(message);
    }

    /** Pièce jointe (photo d'une lésion, d'une dent, de la gorge… ou PDF) envoyée dans la conversation. */
    @Transactional
    public MessageDto envoyerFichier(Utilisateur expediteur, Long conversationId, cd.docteurx.web.dto.ConversationDtos.FichierRequete r) {
        Conversation conversation = accessible(expediteur, conversationId);
        String type = r == null || r.type() == null ? "" : r.type().toLowerCase(java.util.Locale.ROOT).trim();
        if (!TYPES_FICHIER.contains(type)) throw ApiException.requeteInvalide("Fichier refusé : photo (JPEG, PNG, WebP) ou PDF uniquement.");
        byte[] donnees;
        try {
            String b64 = r.donnees() == null ? "" : r.donnees().replaceFirst("^data:[^,]*,", "");
            donnees = java.util.Base64.getDecoder().decode(b64);
        } catch (IllegalArgumentException e) {
            throw ApiException.requeteInvalide("Fichier illisible.");
        }
        if (donnees.length == 0) throw ApiException.requeteInvalide("Fichier vide.");
        if (donnees.length > TAILLE_MAX_FICHIER) throw ApiException.requeteInvalide("Fichier trop lourd (5 Mo au plus).");
        if (!signatureValide(type, donnees)) throw ApiException.requeteInvalide("Le contenu ne correspond pas au type de fichier annoncé.");
        String nom = r.nom() == null || r.nom().isBlank() ? (type.equals("application/pdf") ? "document.pdf" : "photo.jpg")
                : r.nom().trim().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        if (nom.length() > 120) nom = nom.substring(nom.length() - 120);
        String texte = r.texte() == null ? "" : r.texte().trim();
        if (texte.length() > 1000) throw ApiException.requeteInvalide("Légende trop longue (1 000 caractères au plus).");
        MessageChat message = new MessageChat(conversation, expediteur, texte.isEmpty() ? nom : texte);
        message.joindre(nom, type, donnees.length);
        message = messages.save(message);
        fichiers.save(new cd.docteurx.domain.FichierMessage(message, donnees));
        conversation.actualiserActivite(Instant.now());
        Utilisateur destinataire = correspondant(conversation, expediteur);
        boolean image = type.startsWith("image/");
        notificationService.notifierGroupe(destinataire, NotificationService.MESSAGE, conversation.getId(),
                n -> (image ? "Photo" : "Document") + " envoyé" + (image ? "e" : "") + " par " + expediteur.getNom(),
                texte.isEmpty() ? nom : NotificationService.extrait(texte),
                "teleconsultation.html?conversation=" + conversation.getId());
        SignalConversationDto signal = new SignalConversationDto(conversation.getId(), "message");
        notificationService.signaler(destinataire, "conversation", signal);
        notificationService.signaler(expediteur, "conversation", signal);
        return MessageDto.de(message);
    }

    /** Contenu d'une pièce jointe, pour les deux participants seulement. */
    @Transactional(readOnly = true)
    public Object[] fichier(Utilisateur u, Long conversationId, Long messageId) {
        accessible(u, conversationId);
        MessageChat m = messages.findById(messageId)
                .filter(x -> x.getConversation().getId().equals(conversationId) && x.getFichierNom() != null)
                .orElseThrow(() -> ApiException.introuvable("Pièce jointe"));
        byte[] d = fichiers.findByMessageId(m.getId()).orElseThrow(() -> ApiException.introuvable("Pièce jointe")).getDonnees();
        return new Object[] { m.getFichierNom(), m.getFichierType(), d };
    }

    private static boolean signatureValide(String type, byte[] d) {
        if (d.length < 4) return false;
        return switch (type) {
            case "image/jpeg" -> (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8;
            case "image/png" -> (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G';
            case "image/webp" -> d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F';
            case "application/pdf" -> d[0] == '%' && d[1] == 'P' && d[2] == 'D' && d[3] == 'F';
            default -> false;
        };
    }

    /** Trace d'un appel dans le fil de la conversation (« Appel vidéo · 3 min 05 s »). */
    @Transactional
    public void journaliserAppel(Conversation conversation, Utilisateur appelant, String texte) {
        MessageChat ligne = new MessageChat(conversation, appelant, texte);
        ligne.setGenre("appel");
        messages.save(ligne);
        conversation.actualiserActivite(Instant.now());
        conversations.save(conversation);
        SignalConversationDto signal = new SignalConversationDto(conversation.getId(), "message");
        notificationService.signaler(conversation.getPatient(), "conversation", signal);
        notificationService.signaler(conversation.getMedecin(), "conversation", signal);
    }

    /** Conversation accessible à l'utilisateur (patient ou médecin participant). */
    public Conversation pour(Utilisateur utilisateur, Long conversationId) {
        return accessible(utilisateur, conversationId);
    }

    private Conversation accessible(Utilisateur utilisateur, Long conversationId) {
        if (utilisateur.getRole() == Role.PATIENT)
            return conversations.findByIdAndPatientId(conversationId, utilisateur.getId())
                    .orElseThrow(() -> ApiException.introuvable("Conversation"));
        if (utilisateur.getRole() == Role.MEDECIN)
            return conversations.findByIdAndMedecinId(conversationId, utilisateur.getId())
                    .orElseThrow(() -> ApiException.introuvable("Conversation"));
        throw ApiException.interdit();
    }

    private static Utilisateur correspondant(Conversation c, Utilisateur moi) {
        return c.getPatient().getId().equals(moi.getId()) ? c.getMedecin() : c.getPatient();
    }

    private ConversationDto dto(Conversation conversation, Utilisateur utilisateur) {
        boolean patient = utilisateur.getId().equals(conversation.getPatient().getId());
        Utilisateur correspondant = correspondant(conversation, utilisateur);
        var dernier = messages.findTopByConversationIdOrderByCreeLeDescIdDesc(conversation.getId());
        Medecin fiche = medecins.findByUtilisateurId(conversation.getMedecin().getId()).orElse(null);
        return new ConversationDto(conversation.getId(), correspondant.getNom(),
                patient ? (fiche == null ? "Médecin" : fiche.getSpecialite()) : "Patient",
                dernier.map(MessageChat::getContenu).orElse(""),
                dernier.map(m -> m.getExpediteur().getId().equals(utilisateur.getId())).orElse(false),
                conversation.getDerniereActivite(),
                notificationService.messagesNonLus(utilisateur, conversation.getId()),
                patient && fiche != null ? fiche.getId() : null);
    }
}
