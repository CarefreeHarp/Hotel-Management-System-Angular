package com.example.demo.entities;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

/** Guarda solo el resumen del enlace; su valor original únicamente viaja en el correo. */
@Entity
@Getter @Setter @NoArgsConstructor
public class AccountToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 64)
    private String digest;
    @Column(nullable = false)
    private Integer clientId;
    @Column(nullable = false)
    private String email;
    @Column(nullable = false)
    private String purpose;
    @Column(nullable = false)
    private Instant expiresAt;
    @Column(nullable = false)
    private Instant createdAt;
    // El bloqueo del repositorio y esta marca impiden reutilizar el mismo enlace.
    private Instant consumedAt;
}
