package cd.docteurx;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Point d'entrée de Docteur X.
 * Démarre l'API REST (/api/**), sert les pages du dossier static/
 * et se connecte à PostgreSQL.
 */
@SpringBootApplication
@EnableScheduling
public class DocteurXApplication {
    public static void main(String[] args) {
        SpringApplication.run(DocteurXApplication.class, args);
    }
}
