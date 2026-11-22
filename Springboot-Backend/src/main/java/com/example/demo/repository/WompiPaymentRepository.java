package com.example.demo.repository;

import com.example.demo.dto.response.WompiPaymentResultDTO;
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

public interface WompiPaymentRepository extends JpaRepository<WompiPayment, String> {
    // Un resultado de la API, un evento repetido y un regreso del navegador comparten este bloqueo.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT payment FROM WompiPayment payment WHERE payment.reference = :reference")
    Optional<WompiPayment> lockByReference(String reference);

    // Lee los campos del resultado sin abrir la cotización ni conservar una entidad que pueda quedar obsoleta.
    // Solo expone el ID de la reserva cuando el pago quedó aplicado.
    @Query("""
        SELECT new com.example.demo.dto.response.WompiPaymentResultDTO(
            payment.reference,
            payment.status,
            CASE WHEN payment.status = :approvedStatus THEN payment.reservationId ELSE NULL END
        )
        FROM WompiPayment payment
        WHERE payment.reference = :reference
          AND payment.clientId = :clientId
        """)
    Optional<WompiPaymentResultDTO> findResultByReferenceAndClientId(
        String reference,
        Integer clientId,
        Status approvedStatus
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
