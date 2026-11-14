package com.example.demo.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "revoked_jwt")
public class RevokedJWT {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    // Identificador interno de la revocación, generado por la base de datos.
    private Long id;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    // Huella SHA-256 única del JWT. La tabla no conserva una copia utilizable de la credencial.
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    // Instante UTC del vencimiento firmado en el JWT. Solo se elimina después de ese instante real.
    private Instant expiresAt;

    protected RevokedJWT() {
    }

    public RevokedJWT(
        String tokenHash,
        Instant expiresAt
    ) {
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }
}
