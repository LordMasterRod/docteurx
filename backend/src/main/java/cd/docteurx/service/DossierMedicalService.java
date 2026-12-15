package cd.docteurx.service;

import cd.docteurx.domain.Conversation;
import cd.docteurx.domain.Medecin;
import cd.docteurx.domain.MessageChat;
import cd.docteurx.domain.Ordonnance;
import cd.docteurx.domain.Role;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.AlerteUrgenceRepository;
import cd.docteurx.repository.ConversationRepository;
import cd.docteurx.repository.DemandeConsultationRepository;
import cd.docteurx.repository.FichierMessageRepository;
import cd.docteurx.repository.MedecinRepository;
import cd.docteurx.repository.MessageChatRepository;
import cd.docteurx.repository.OrdonnanceRepository;
import cd.docteurx.repository.PieceJointeRepository;
import cd.docteurx.web.ApiException;
import cd.docteurx.web.dto.DossierDtos.*;
import cd.docteurx.web.dto.OrdonnanceDtos.OrdonnanceDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dossier complet d'un patient pour le médecin de la consultation :
 * identité (âge, sexe), demande en cours, pré-diagnostics et ordonnances avec photos,
 * pièces jointes de toutes ses consultations, consultations précédentes et alertes d'urgence.
 * Chaque ouverture est tracée dans le journal d'audit.
 */
@Service
public class DossierMedicalService {

    private final ConversationRepository conversations;
    private final MessageChatRepository messages;
    private final FichierMessageRepository fichiers;
    private final OrdonnanceRepository ordonnances;
    private final PieceJointeRepository pieces;
    private final AlerteUrgenceRepository urgences;
    private final MedecinRepository medecins;
    private final DemandeConsultationRepository demandes;
    private final AuditService audit;

    public DossierMedicalService(ConversationRepository conversations, MessageChatRepository messages,
                                 FichierMessageRepository fichiers, OrdonnanceRepository ordonnances,
                                 PieceJointeRepository pieces, AlerteUrgenceRepository urgences,
                                 MedecinRepository medecins, DemandeConsultationRepository demandes, AuditService audit) {
        this.conversations = conversations;
        this.messages = messages;
        this.fichiers = fichiers;
        this.ordonnances = ordonnances;
        this.pieces = pieces;
        this.urgences = urgences;
        this.medecins = medecins;
        this.demandes = demandes;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public DossierCompletDto dossier(Utilisateur medecin, Long conversationId) {
        Conversation c = conversationDuMedecin(medecin, conversationId);
        Utilisateur p = c.getPatient();

        var patient = new PatientDto(p.getId(), p.getNom(), DemandeConsultationService.age(p.getDateNaissance()),
                p.getSexe(), p.getDateNaissance(), p.getTelephone(), p.getEmail(), p.getCreeLe());

        var demande = demandes.findFirstByConversationIdOrderByPriseLeDesc(c.getId())
                .map(d -> new DemandeCouranteDto(d.getId(), d.getSpecialite(), d.getMotif(), d.getOrdonnanceId(),
                        d.getCreeLe(), d.getPriseLe()))
                .orElse(null);

        List<Ordonnance> ords = ordonnances.findByPatientIdOrderByCreeLeDesc(p.getId());
        Map<Long, List<Long>> photos = new HashMap<>();
        if (!ords.isEmpty())
            for (Object[] l : pieces.idsParOrdonnance(ords.stream().map(Ordonnance::getId).toList()))
                photos.computeIfAbsent((Long) l[0], k -> new ArrayList<>()).add((Long) l[1]);
        List<OrdonnanceDto> ordonnancesDto = ords.stream()
                .map(o -> OrdonnanceDto.de(o, photos.getOrDefault(o.getId(), List.of()))).toList();

        List<FichierDossierDto> fichiersDto = messages.fichiersDuPatient(p.getId()).stream()
                .map(m -> new FichierDossierDto(m.getId(), m.getConversation().getId(), m.getFichierNom(), m.getFichierType(),
                        m.getFichierTaille(), m.getCreeLe(),
                        m.getExpediteur().getId().equals(p.getId()) ? "Patient" : m.getExpediteur().getNom(),
                        m.getConversation().getMedecin().getNom(), m.getConversation().getId().equals(c.getId())))
                .toList();

        List<ConsultationDto> consultations = conversations.findByPatientIdOrderByDerniereActiviteDesc(p.getId()).stream()
                .map(x -> new ConsultationDto(x.getId(), x.getMedecin().getNom(),
                        medecins.findByUtilisateurId(x.getMedecin().getId()).map(Medecin::getSpecialite).orElse(null),
                        x.getCreeLe(), x.getDerniereActivite(), messages.countByConversationIdAndGenreIsNull(x.getId()),
                        x.getId().equals(c.getId())))
                .toList();

        List<UrgenceResumeDto> alertes = urgences.findByPatientIdOrderByCreeLeDesc(p.getId()).stream()
                .map(a -> new UrgenceResumeDto(a.getId(), a.getSituation(), a.getStatut().code(), a.getCreeLe(), a.getNoteCloture()))
                .toList();

        audit.noterUneFois(medecin, AuditService.DOSSIER_CONSULTE, "patient", p.getId(),
                "Dossier complet de " + p.getNom() + " (conversation " + c.getId() + ")", Duration.ofMinutes(10));
        return new DossierCompletDto(patient, demande, ordonnancesDto, fichiersDto, consultations, alertes);
    }

    /** Pièce jointe d'une consultation du même patient (y compris avec un autre médecin). */
    @Transactional(readOnly = true)
    public Object[] fichier(Utilisateur medecin, Long conversationId, Long messageId) {
        Conversation c = conversationDuMedecin(medecin, conversationId);
        MessageChat m = messages.findById(messageId)
                .filter(x -> x.getFichierNom() != null && x.getConversation().getPatient().getId().equals(c.getPatient().getId()))
                .orElseThrow(() -> ApiException.introuvable("Pièce jointe"));
        byte[] d = fichiers.findByMessageId(m.getId()).orElseThrow(() -> ApiException.introuvable("Pièce jointe")).getDonnees();
        if (!m.getConversation().getId().equals(c.getId()))
            audit.noterUneFois(medecin, AuditService.PHOTO_CONSULTEE, "message", m.getId(),
                    "Pièce jointe d'une consultation précédente de " + c.getPatient().getNom(), Duration.ofMinutes(10));
        return new Object[] { m.getFichierNom(), m.getFichierType(), d };
    }

    private Conversation conversationDuMedecin(Utilisateur medecin, Long conversationId) {
        if (medecin.getRole() != Role.MEDECIN) throw ApiException.interdit();
        return conversations.findByIdAndMedecinId(conversationId, medecin.getId())
                .orElseThrow(() -> ApiException.introuvable("Conversation"));
    }
}
