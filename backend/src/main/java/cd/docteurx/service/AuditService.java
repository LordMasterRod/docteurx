package cd.docteurx.service;

import cd.docteurx.domain.JournalAudit;
import cd.docteurx.domain.Utilisateur;
import cd.docteurx.repository.JournalAuditRepository;
import cd.docteurx.web.dto.AuditDtos.EntreeAuditDto;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Journal d'audit : consultations de dossiers, décisions sur les comptes, connexions, urgences.
 * Les entrées sont écrites dans la transaction en cours (une action annulée n'est pas tracée),
 * sauf {@link #noterHorsTransaction} pour les échecs (connexion refusée).
 */
@Service
public class AuditService {

    public static final String CONNEXION = "connexion";
    public static final String CONNEXION_ECHEC = "connexion_echec";
    public static final String CONNEXION_BLOQUEE = "connexion_bloquee";
    public static final String MOT_DE_PASSE = "mot_de_passe";
    public static final String DOSSIER_CONSULTE = "dossier_consulte";
    public static final String PHOTO_CONSULTEE = "photo_consultee";
    public static final String ORDONNANCE_VALIDEE = "ordonnance_validee";
    public static final String ORDONNANCE_AJUSTEE = "ordonnance_ajustee";
    public static final String COMPTE_DECISION = "compte_decision";
    public static final String COMPTE_CREE = "compte_cree";
    public static final String COMPTE_SUSPENDU = "compte_suspendu";
    public static final String COMPTE_REACTIVE = "compte_reactive";
    public static final String MDP_REINITIALISE = "mdp_reinitialise";
    public static final String URGENCE_CONSULTEE = "urgence_consultee";
    public static final String URGENCE_PRISE = "urgence_prise";
    public static final String URGENCE_AMBULANCE = "urgence_ambulance";
    public static final String URGENCE_CLOTUREE = "urgence_cloturee";
    public static final String GARDE = "garde";
    public static final String CONSENTEMENT = "consentement";
    public static final String EXPORT_JOURNAL = "export_journal";

    private static final DateTimeFormatter CSV_DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.FRENCH).withZone(ZoneId.of("Africa/Kinshasa"));

    private final JournalAuditRepository journal;
    private final org.springframework.transaction.support.TransactionTemplate nouvelleTransaction;
    private final java.util.Map<String, Instant> dernieresTraces = new java.util.concurrent.ConcurrentHashMap<>();

    public AuditService(JournalAuditRepository journal, org.springframework.transaction.PlatformTransactionManager tx) {
        this.journal = journal;
        this.nouvelleTransaction = new org.springframework.transaction.support.TransactionTemplate(tx);
        this.nouvelleTransaction.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Trace une consultation au plus une fois par période (une page rafraîchie en temps réel ne remplit pas le journal).
     * Écrit dans sa propre transaction : utilisable depuis une lecture seule.
     */
    public void noterUneFois(Utilisateur acteur, String action, String cibleType, Long cibleId, String detail,
                             java.time.Duration periode) {
        String cle = (acteur == null ? "-" : acteur.getId()) + ":" + action + ":" + cibleType + ":" + cibleId;
        Instant maintenant = Instant.now();
        Instant derniere = dernieresTraces.get(cle);
        if (derniere != null && derniere.isAfter(maintenant.minus(periode))) return;
        dernieresTraces.put(cle, maintenant);
        if (dernieresTraces.size() > 50_000) dernieresTraces.clear();
        String ip = ipCourante();
        nouvelleTransaction.executeWithoutResult(t -> journal.save(new JournalAudit(acteur, action, cibleType, cibleId, detail, ip)));
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void noter(Utilisateur acteur, String action, String cibleType, Long cibleId, String detail) {
        journal.save(new JournalAudit(acteur, action, cibleType, cibleId, detail, ipCourante()));
    }

    /** Écrit même si la transaction appelante est annulée (tentative de connexion refusée). */
    public void noterHorsTransaction(Utilisateur acteur, String action, String cibleType, Long cibleId, String detail) {
        String ip = ipCourante();
        nouvelleTransaction.executeWithoutResult(t -> journal.save(new JournalAudit(acteur, action, cibleType, cibleId, detail, ip)));
    }

    @Transactional(readOnly = true)
    public List<EntreeAuditDto> rechercher(Long avant, String action, String cibleType, Long cibleId,
                                           Instant depuis, String q, int limite) {
        return chercher(avant, action, cibleType, cibleId, depuis, q, Math.max(1, Math.min(limite, 500)))
                .stream().map(EntreeAuditDto::de).toList();
    }

    /**
     * Journal d'une pharmacie : actions de son pharmacien, actions sur la fiche ou le stock de l'officine,
     * et événements sur ses commandes (passées, payées, annulées par le patient).
     */
    @Transactional(readOnly = true)
    public List<EntreeAuditDto> rechercherOfficine(Long officineId, Long pharmacienId, Long avant, String q, int limite) {
        String motif = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
        Specification<JournalAudit> spec = (root, query, cb) -> {
            var sous = query.subquery(Long.class);
            var c = sous.from(cd.docteurx.domain.Commande.class);
            sous.select(c.get("id")).where(cb.equal(c.get("officine").get("id"), officineId));
            List<jakarta.persistence.criteria.Predicate> p = new ArrayList<>();
            p.add(cb.or(
                    cb.equal(root.get("acteurId"), pharmacienId),
                    cb.and(cb.equal(root.get("cibleType"), "officine"), cb.equal(root.get("cibleId"), officineId)),
                    cb.and(cb.equal(root.get("cibleType"), "commande"), root.get("cibleId").in(sous))));
            if (avant != null) p.add(cb.lessThan(root.get("id"), avant));
            if (motif != null) p.add(cb.or(
                    cb.like(cb.lower(cb.coalesce(root.get("acteurNom"), "")), motif),
                    cb.like(cb.lower(cb.coalesce(root.get("detail"), "")), motif),
                    cb.like(cb.lower(root.get("action")), motif)));
            return cb.and(p.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return journal.findAll(spec, PageRequest.of(0, Math.max(1, Math.min(limite, 500)), Sort.by(Sort.Direction.DESC, "id")))
                .getContent().stream().map(EntreeAuditDto::de).toList();
    }

    /** Export CSV (séparateur « ; », lisible par Excel en français), 10 000 lignes au plus. */
    @Transactional
    public String exporterCsv(Utilisateur admin, String action, Instant depuis, String q) {
        List<JournalAudit> lignes = chercher(null, action, null, null, depuis, q, 10_000);
        StringBuilder sb = new StringBuilder("﻿id;date;acteur;role;action;cible;cible_id;detail;ip\n");
        for (JournalAudit j : lignes) {
            sb.append(j.getId()).append(';')
              .append(CSV_DATE.format(j.getQuand())).append(';')
              .append(csv(j.getActeurNom())).append(';')
              .append(csv(j.getActeurRole())).append(';')
              .append(csv(j.getAction())).append(';')
              .append(csv(j.getCibleType())).append(';')
              .append(j.getCibleId() == null ? "" : j.getCibleId()).append(';')
              .append(csv(j.getDetail())).append(';')
              .append(csv(j.getIp())).append('\n');
        }
        noter(admin, EXPORT_JOURNAL, null, null, lignes.size() + " ligne(s) exportée(s)");
        return sb.toString();
    }

    private List<JournalAudit> chercher(Long avant, String action, String cibleType, Long cibleId,
                                        Instant depuis, String q, int limite) {
        String a = vide(action), t = vide(cibleType);
        String motif = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
        Specification<JournalAudit> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> p = new ArrayList<>();
            if (avant != null) p.add(cb.lessThan(root.get("id"), avant));
            if (a != null) p.add(cb.equal(root.get("action"), a));
            if (t != null) p.add(cb.equal(root.get("cibleType"), t));
            if (cibleId != null) p.add(cb.equal(root.get("cibleId"), cibleId));
            if (depuis != null) p.add(cb.greaterThanOrEqualTo(root.get("quand"), depuis));
            if (motif != null) p.add(cb.or(
                    cb.like(cb.lower(cb.coalesce(root.get("acteurNom"), "")), motif),
                    cb.like(cb.lower(cb.coalesce(root.get("detail"), "")), motif),
                    cb.like(cb.lower(root.get("action")), motif)));
            return cb.and(p.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return journal.findAll(spec, PageRequest.of(0, limite, Sort.by(Sort.Direction.DESC, "id"))).getContent();
    }

    /** Adresse du client (premier élément de X-Forwarded-For derrière le proxy de Render). */
    public static String ip(HttpServletRequest req) {
        if (req == null) return null;
        String fwd = req.getHeader("X-Forwarded-For");
        String ip = fwd != null && !fwd.isBlank() ? fwd.split(",")[0].trim() : req.getRemoteAddr();
        return ip == null ? null : ip.length() > 60 ? ip.substring(0, 60) : ip;
    }

    private static String ipCourante() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a) return ip(a.getRequest());
        return null;
    }

    private static String vide(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    private static String csv(String v) {
        if (v == null) return "";
        String s = v.replace("\r", " ").replace("\n", " ");
        // Neutralise les formules interprétées par les tableurs (=, +, -, @)
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return s.contains(";") || s.contains("\"") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }
}
