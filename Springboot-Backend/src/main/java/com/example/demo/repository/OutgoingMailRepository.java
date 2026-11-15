package com.example.demo.repository;

import com.example.demo.entities.OutgoingMail;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Recupera lotes pequeños y bloquea cada mensaje para evitar envíos simultáneos. */
public interface OutgoingMailRepository extends JpaRepository<OutgoingMail, Long> {
    List<OutgoingMail> findTop10BySentAtIsNullAndAttemptsLessThanAndNextAttemptAtBeforeOrderByIdAsc(int attempts, Instant now);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select mail from OutgoingMail mail where mail.id = :id")
    Optional<OutgoingMail> lockById(@Param("id") Long id);
}
