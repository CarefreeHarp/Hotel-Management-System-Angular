package com.example.demo.service;

import com.example.demo.DataLoader;
import com.example.demo.security.JWTGenerator;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/** Restablece los datos de demostración en PostgreSQL dentro de una transacción. */
@Service
public class DatabaseResetService {
    private final EntityManager entityManager;
    private final ObjectProvider<DataLoader> dataLoader;
    private final Environment environment;
    private final JWTGenerator tokens;

    public DatabaseResetService(
        EntityManager entityManager,
        ObjectProvider<DataLoader> dataLoader,
        Environment environment,
        JWTGenerator tokens
    ) {
        this.entityManager = entityManager;
        this.dataLoader = dataLoader;
        this.environment = environment;
        this.tokens = tokens;
    }

    /** Borra las tablas conocidas y carga los ejemplos. Un fallo revierte la transacción. */
    @Transactional
    public void resetDatabase() {
        // TRUNCATE es transaccional en PostgreSQL. No se usa en H2, donde no tiene la misma garantía.
        if (!environment.matchesProfiles("postgres")) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Database reset requires the postgres profile."
            );
        }
        DataLoader loader = dataLoader.getIfAvailable();
        if (loader == null) {
            throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Demo data loader is unavailable."
            );
        }

        // Sin CASCADE, una nueva tabla relacionada detiene el proceso en lugar de borrar datos ajenos.
        entityManager
            .createNativeQuery("""
            TRUNCATE TABLE
                account_token, administrator, chat_message, chat_photo, client, folio, folio_item, notification,
                operator, outgoing_mail, payment, rating, refund, reservation,
                reservation_guest_origin, reservation_service, revoked_jwt, roles,
                room, room_holds, room_type, room_type_secondary_photo, service,
                service_secondary_image, subscriptions, user_roles, users,
                wompi_payments, worker
            RESTART IDENTITY
            """)
            .executeUpdate();
        entityManager.clear();
        loader.run();

        // Tras confirmar, los tokens previos no pueden identificar las cuentas recreadas.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                tokens.invalidateSessions();
            }
        });
    }
}
