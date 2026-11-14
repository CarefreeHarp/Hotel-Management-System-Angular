package com.example.demo.repository;

import com.example.demo.entities.RevokedJWT;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RevokedJWTRepository extends JpaRepository<RevokedJWT, Long> {
    boolean existsByTokenHash(String tokenHash);

    long deleteByExpiresAtLessThanEqual(Instant now);
}
