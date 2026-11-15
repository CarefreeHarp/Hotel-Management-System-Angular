package com.example.demo.repository;

import com.example.demo.entities.AccountToken;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Consultas de enlaces con bloqueo al consumirlos y control de solicitudes repetidas. */
public interface AccountTokenRepository extends JpaRepository<AccountToken, Long> {
    Optional<AccountToken> findByDigest(String digest);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select token from AccountToken token where token.digest = :digest")
    Optional<AccountToken> lockByDigest(@Param("digest") String digest);
    boolean existsByClientIdAndEmailAndPurposeAndCreatedAtAfter(Integer clientId, String email, String purpose, Instant since);
    // Al cambiar contraseña se invalidan también los demás enlaces de recuperación pendientes.
    @Modifying
    @Query("update AccountToken token set token.consumedAt = :now where token.clientId = :clientId and token.purpose = :purpose and token.consumedAt is null")
    int consumeAll(@Param("clientId") Integer clientId, @Param("purpose") String purpose, @Param("now") Instant now);
}
