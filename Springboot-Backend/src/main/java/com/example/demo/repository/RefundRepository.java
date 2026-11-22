package com.example.demo.repository;

import com.example.demo.entities.Refund;
import com.example.demo.entities.enums.PaymentStatus;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface RefundRepository extends JpaRepository<Refund, Integer> {
    List<Refund> findByFolio_FolioIdOrderByRefundedAtAsc(Integer folioId);

    // Las devoluciones con envío registrado se concilian sin volver a emitir un cargo incierto.
    @Query("""
        SELECT refund.refundId
        FROM Refund refund
        WHERE refund.status = :status
          AND refund.wompiTransactionId IS NOT NULL
          AND refund.wompiSubmittedAt IS NULL
        ORDER BY refund.refundId
        """)
    List<Integer> findUnsubmittedWompiRefundIds(
        PaymentStatus status,
        Pageable page
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT refund FROM Refund refund WHERE refund.refundId = :id")
    Optional<Refund> lockRefund(Integer id);
}
