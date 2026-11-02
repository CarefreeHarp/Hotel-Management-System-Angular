package com.example.demo.repository;

import com.example.demo.entities.Folio;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FolioRepository extends JpaRepository<Folio, Integer> {
    List<Folio> findBySubscription_SubscriptionId(Integer id);

    Optional<Folio> findBySubscription_SubscriptionIdAndBillingDate(Integer id, LocalDate day);

    List<Folio> findByBillingClientIdOrderByIssuedAtDesc(Integer id);

    Optional<Folio> findByReservation_ReservationId(Integer id);
}
