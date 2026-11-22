package com.example.demo.repository;

import com.example.demo.entities.WompiPayment;
import com.example.demo.entities.WompiPayment.Kind;
import com.example.demo.entities.WompiPayment.Status;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface WompiPaymentRepository extends JpaRepository<WompiPayment, String> {
    // Un resultado de la API, un evento repetido y un regreso del navegador comparten este bloqueo.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT payment FROM WompiPayment payment WHERE payment.reference = :reference")
    Optional<WompiPayment> lockByReference(String reference);

    // PostgreSQL necesita una transacción abierta para leer la cotización almacenada como objeto grande.
    // La lectura termina antes de que el servicio consulte a Wompi por la red.
    @Transactional(readOnly = true)
    Optional<WompiPayment> findByReferenceAndClientId(
        String reference,
        Integer clientId
    );

    boolean existsBySubscriptionIdAndRenewalDateAndKind(
        Integer subscriptionId,
        LocalDate renewalDate,
        Kind kind
    );

    boolean existsByClientIdAndKindInAndStatusIn(
        Integer clientId,
        Collection<Kind> kinds,
        Collection<Status> statuses
    );

    @Query("""
        SELECT payment.reference
        FROM WompiPayment payment
        WHERE payment.status IN :statuses
          AND payment.nextCheckAt <= :now
        ORDER BY payment.nextCheckAt, payment.reference
        """)
    List<String> findReferencesToProcess(
        Collection<Status> statuses,
        Instant now,
        Pageable page
    );
}
