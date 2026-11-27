package cd.docteurx.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Ajustements de schéma que la mise à jour automatique d'Hibernate (ddl-auto=update) ne fait pas.
 * Exécuté au démarrage, avant les données de démonstration ; chaque instruction est idempotente.
 * <ul>
 *   <li>Hibernate crée une contrainte CHECK sur chaque colonne d'énumération à la création de la table,
 *       sans jamais la mettre à jour : une nouvelle valeur (ex. rôle URGENTISTE) serait refusée par la base.
 *       Ces contraintes sont retirées ; les valeurs restent contrôlées par le code Java.</li>
 *   <li>Un appel peut désormais être lié à une alerte d'urgence plutôt qu'à une conversation.</li>
 * </ul>
 * À remplacer par des migrations versionnées (Flyway) : voir la checklist du plan.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MigrationsSchema implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(MigrationsSchema.class);
    private static final List<String> TABLES = List.of(
            "utilisateur", "alerte_urgence", "appel", "ordonnance", "notification", "commande", "journal_audit", "paiement");

    private final JdbcTemplate jdbc;

    public MigrationsSchema(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void run(ApplicationArguments args) {
        try {
            String produit = jdbc.execute((java.sql.Connection c) -> c.getMetaData().getDatabaseProductName());
            if (produit == null || !produit.toLowerCase().contains("postgres")) return;
            List<String[]> contraintes = jdbc.query("""
                    select c.conrelid::regclass::text, c.conname from pg_constraint c
                    join pg_class t on t.oid = c.conrelid
                    where c.contype = 'c' and t.relname = any (?)
                      and pg_get_constraintdef(c.oid) like '%ANY%ARRAY[%'""",
                    (rs, i) -> new String[]{rs.getString(1), rs.getString(2)},
                    (Object) TABLES.toArray(new String[0]));
            for (String[] c : contraintes) {
                jdbc.execute("alter table " + c[0] + " drop constraint if exists \"" + c[1] + "\"");
                LOG.info("Contrainte d'énumération {} retirée de {}", c[1], c[0]);
            }
            Integer nonNul = jdbc.queryForObject("""
                    select count(*) from information_schema.columns
                    where table_name = 'appel' and column_name = 'conversation_id' and is_nullable = 'NO'""", Integer.class);
            if (nonNul != null && nonNul > 0) {
                jdbc.execute("alter table appel alter column conversation_id drop not null");
                LOG.info("appel.conversation_id accepte désormais les appels d'urgence");
            }
        } catch (RuntimeException e) {
            LOG.warn("Ajustements de schéma non appliqués : {}", e.getMessage());
        }
    }
}
