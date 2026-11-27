package cd.docteurx.service;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limite les tentatives de connexion échouées : 5 par compte et 20 par adresse IP sur 15 minutes.
 * Gardé en mémoire (une seule instance du serveur) ; un succès remet le compteur du compte à zéro.
 */
@Component
public class LimiteurConnexion {

    public static final int MAX_PAR_COMPTE = 5;
    public static final int MAX_PAR_IP = 20;
    public static final Duration FENETRE = Duration.ofMinutes(15);

    private final Map<String, Deque<Long>> echecs = new ConcurrentHashMap<>();

    /** Minutes d'attente restantes si la clé est bloquée, 0 sinon. */
    public long attente(String email, String ip) {
        long maintenant = System.currentTimeMillis();
        long a = attente("c:" + email, MAX_PAR_COMPTE, maintenant);
        long b = ip == null ? 0 : attente("i:" + ip, MAX_PAR_IP, maintenant);
        return Math.max(a, b);
    }

    public void echec(String email, String ip) {
        long maintenant = System.currentTimeMillis();
        ajouter("c:" + email, maintenant);
        if (ip != null) ajouter("i:" + ip, maintenant);
        if (echecs.size() > 50_000) echecs.clear(); // garde-fou mémoire
    }

    public void succes(String email) { echecs.remove("c:" + email); }

    private long attente(String cle, int max, long maintenant) {
        Deque<Long> d = echecs.get(cle);
        if (d == null) return 0;
        synchronized (d) {
            purger(d, maintenant);
            if (d.size() < max) return 0;
            long libre = d.peekFirst() + FENETRE.toMillis() - maintenant;
            return Math.max(1, (libre + 59_999) / 60_000);
        }
    }

    private void ajouter(String cle, long maintenant) {
        Deque<Long> d = echecs.computeIfAbsent(cle, k -> new ArrayDeque<>());
        synchronized (d) {
            purger(d, maintenant);
            d.addLast(maintenant);
        }
    }

    private static void purger(Deque<Long> d, long maintenant) {
        while (!d.isEmpty() && d.peekFirst() < maintenant - FENETRE.toMillis()) d.pollFirst();
    }
}
