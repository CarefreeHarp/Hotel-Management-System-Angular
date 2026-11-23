package com.example.demo;

import com.example.demo.entities.enums.NotificationType;
import jakarta.persistence.EntityManager;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ajusta en PostgreSQL lo que ddl-auto=update no cambia en una tabla existente. Hibernate crea la
 * columna notification.type con un CHECK que lista los valores del enum; al agregar tipos nuevos,
 * como los del chat, el CHECK antiguo rechazaría esos avisos. Se reemplaza en cada arranque con los
 * valores actuales de NotificationType, antes de DataLoader. H2 recrea las tablas y no lo necesita.
 */
@Component
@Profile("postgres")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PostgresSchemaUpdater implements CommandLineRunner {
    private final EntityManager entityManager;

    public PostgresSchemaUpdater(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public void run(String... args) {
        // Los valores salen del enum compilado, no de datos externos: no hay entrada del usuario en la sentencia.
        String types = Arrays
            .stream(NotificationType.values())
            .map(type -> "'" + type.name() + "'")
            .collect(Collectors.joining(", "));
        // PostgreSQL nombra notification_type_check al CHECK que Hibernate declara junto a la columna.
        // Ambos cambios van en un solo ALTER: la tabla nunca queda sin restricción.
        entityManager
            .createNativeQuery("ALTER TABLE notification DROP CONSTRAINT IF EXISTS notification_type_check, "
                + "ADD CONSTRAINT notification_type_check CHECK (type IN (" + types + "))")
            .executeUpdate();
    }
}
