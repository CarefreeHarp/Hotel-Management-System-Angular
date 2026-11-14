package com.example.demo.service;

import com.example.demo.entities.RevokedJWT;
import com.example.demo.repository.RevokedJWTRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RevokedJWTService {
    private final RevokedJWTRepository revokedTokens;

    public RevokedJWTService(RevokedJWTRepository revokedTokens) {
        this.revokedTokens = revokedTokens;
    }

    // El filtro llama aquí solo después de verificar firma y vencimiento con la clave del servidor.
    @Transactional(readOnly = true)
    public boolean isRevoked(String token) {
        return revokedTokens.existsByTokenHash(hash(token));
    }

    // La restricción única impide que dos renovaciones del mismo JWT registren dos revocaciones válidas.
    @Transactional
    public void revoke(
        String token,
        Instant expiresAt
    ) {
        String tokenHash = hash(token);
        if (revokedTokens.existsByTokenHash(tokenHash)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token has been revoked.");
        }
        try {
            revokedTokens.saveAndFlush(new RevokedJWT(
                tokenHash,
                expiresAt
            ));
        } catch (DataIntegrityViolationException exception) {
            // Otra petición ya consumió este JWT. La transacción actual se revierte.
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token has been revoked.", exception);
        }
    }

    // La medianoche de esta tarea usa tiempo real UTC. El reloj virtual del hotel no controla los JWT.
    @Scheduled(cron = "0 0 0 * * *", zone = "UTC")
    @Transactional
    public void deleteExpired() {
        revokedTokens.deleteByExpiresAtLessThanEqual(Instant.now());
    }

    private String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
