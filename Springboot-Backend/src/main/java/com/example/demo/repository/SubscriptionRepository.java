package com.example.demo.repository;

import com.example.demo.entities.Subscription;
import com.example.demo.entities.enums.SubscriptionStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubscriptionRepository extends JpaRepository<Subscription, Integer> {
    boolean existsByClient_ClientId(Integer clientId);

    Optional<Subscription> findByClient_ClientId(Integer clientId);

    // El bloqueo del cliente se adquiere primero en todos los flujos de suscripción.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT subscription
            FROM Subscription subscription
            WHERE subscription.client.clientId = :clientId
            """)
    Optional<Subscription> lockByClientId(@Param("clientId") Integer clientId);

    // Solo devuelve identificadores para coordinar una transacción independiente por suscripción.
    @Query("""
            SELECT subscription.client.clientId
            FROM Subscription subscription
            WHERE subscription.renewalDate <= :day
            ORDER BY subscription.subscriptionId
            """)
    List<Integer> findDueClientIds(@Param("day") LocalDate day);

    // Recordatorios de medianoche: planes al día que renuevan pronto y atrasados en su último día de gracia.
    List<Subscription> findByStatusAndRenewalDate(SubscriptionStatus status, LocalDate renewalDate);
}
