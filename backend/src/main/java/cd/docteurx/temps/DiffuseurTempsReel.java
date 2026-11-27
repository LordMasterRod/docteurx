package cd.docteurx.temps;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Flux temps réel (Server-Sent Events) par utilisateur : notifications, messages, urgences.
 * Les connexions sont gardées en mémoire : adapté à une seule instance du serveur.
 * Le navigateur s'abonne avec un ticket à usage unique (EventSource ne transmet pas d'en-tête).
 */
@Component
public class DiffuseurTempsReel {

    private static final Logger LOG = LoggerFactory.getLogger(DiffuseurTempsReel.class);
    private static final Duration DUREE_TICKET = Duration.ofSeconds(60);
    private static final long DUREE_FLUX_MS = Duration.ofMinutes(30).toMillis();
    private static final int MAX_FLUX_PAR_UTILISATEUR = 6;

    private record Ticket(Long utilisateurId, Instant expire) { }

    private final Map<Long, List<SseEmitter>> flux = new ConcurrentHashMap<>();
    private final Map<String, Ticket> tickets = new ConcurrentHashMap<>();
    /** Dernière déconnexion de chaque utilisateur : tolère une courte coupure (changement de page, réseau). */
    private final Map<Long, Instant> deconnexions = new ConcurrentHashMap<>();
    private final SecureRandom aleatoire = new SecureRandom();

    /** Ticket valable 60 s, échangé une seule fois contre un flux. */
    public String emettreTicket(Long utilisateurId) {
        purgerTickets();
        byte[] octets = new byte[18];
        aleatoire.nextBytes(octets);
        String valeur = HexFormat.of().formatHex(octets);
        tickets.put(valeur, new Ticket(utilisateurId, Instant.now().plus(DUREE_TICKET)));
        return valeur;
    }

    /** Consomme le ticket ; renvoie l'utilisateur ou null si le ticket est inconnu ou expiré. */
    public Long consommerTicket(String valeur) {
        if (valeur == null) return null;
        Ticket t = tickets.remove(valeur);
        return t == null || Instant.now().isAfter(t.expire()) ? null : t.utilisateurId();
    }

    public SseEmitter ouvrir(Long utilisateurId) {
        SseEmitter emetteur = new SseEmitter(DUREE_FLUX_MS);
        List<SseEmitter> liste = flux.computeIfAbsent(utilisateurId, k -> new CopyOnWriteArrayList<>());
        while (liste.size() >= MAX_FLUX_PAR_UTILISATEUR) {
            SseEmitter ancien = liste.remove(0);
            ancien.complete();
        }
        liste.add(emetteur);
        Runnable retirer = () -> retirer(utilisateurId, emetteur);
        emetteur.onCompletion(retirer);
        emetteur.onTimeout(retirer);
        emetteur.onError(e -> retirer.run());
        try {
            emetteur.send(SseEmitter.event().name("pret").data("ok").reconnectTime(5000));
        } catch (IOException e) {
            retirer.run();
        }
        return emetteur;
    }

    /** Envoie l'événement une fois la transaction validée (ou tout de suite hors transaction). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void surEvenement(EvenementTempsReel e) {
        envoyer(e.utilisateurId(), e.nom(), e.donnees());
    }

    public void envoyer(Long utilisateurId, String nom, Object donnees) {
        List<SseEmitter> liste = flux.get(utilisateurId);
        if (liste == null) return;
        for (SseEmitter emetteur : liste) {
            try {
                emetteur.send(SseEmitter.event().name(nom).data(donnees, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException e) {
                retirer(utilisateurId, emetteur);
            }
        }
    }

    public boolean estConnecte(Long utilisateurId) {
        List<SseEmitter> liste = flux.get(utilisateurId);
        return liste != null && !liste.isEmpty();
    }

    /** Connecté, ou déconnecté depuis moins de {@code tolerance} (rechargement de page, réseau mobile instable). */
    public boolean present(Long utilisateurId, Duration tolerance) {
        if (estConnecte(utilisateurId)) return true;
        Instant d = deconnexions.get(utilisateurId);
        return d != null && d.isAfter(Instant.now().minus(tolerance));
    }

    /** Envoie un événement à tous les utilisateurs connectés (ex. disponibilité des médecins). */
    public void diffuserATous(String nom, Object donnees) {
        for (Long id : flux.keySet()) envoyer(id, nom, donnees);
    }

    /** Commentaire SSE toutes les 25 s : garde la connexion ouverte derrière les proxys. */
    @Scheduled(fixedRate = 25_000)
    public void battement() {
        flux.forEach((id, liste) -> {
            for (SseEmitter emetteur : liste) {
                try {
                    emetteur.send(SseEmitter.event().comment("ping"));
                } catch (IOException | IllegalStateException e) {
                    retirer(id, emetteur);
                }
            }
        });
        purgerTickets();
    }

    private void retirer(Long utilisateurId, SseEmitter emetteur) {
        List<SseEmitter> liste = flux.get(utilisateurId);
        if (liste == null) return;
        liste.remove(emetteur);
        if (liste.isEmpty()) {
            flux.remove(utilisateurId, liste);
            deconnexions.put(utilisateurId, Instant.now());
        }
    }

    private void purgerTickets() {
        Instant maintenant = Instant.now();
        tickets.entrySet().removeIf(e -> maintenant.isAfter(e.getValue().expire()));
    }

    public int connexionsOuvertes() {
        int n = flux.values().stream().mapToInt(List::size).sum();
        LOG.debug("{} flux temps réel ouverts", n);
        return n;
    }
}
