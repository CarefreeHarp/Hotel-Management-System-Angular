package com.example.demo.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Guarda solo el resumen del enlace; su valor original únicamente viaja en el correo. */
@Entity
@Getter @Setter @NoArgsConstructor
public class AccountToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    // Identificador generado por la base de datos.
    private Long id;
    @Column(nullable = false, unique = true, length = 64)
    // Resumen único del enlace. El valor original no se almacena aquí.
    private String digest;
    @Column(nullable = false)
    // Identificador obligatorio del cliente asociado al enlace.
    private Integer clientId;
    @Column(nullable = false)
    // Correo obligatorio al que se destinó el enlace.
    private String email;
    @Column(nullable = false)
    // Propósito obligatorio que distingue confirmación y recuperación.
    private String purpose;
    @Column(nullable = false)
    // Fecha real obligatoria después de la cual el enlace no puede consumirse.
    private Instant expiresAt;
    @Column(nullable = false)
    // Fecha real obligatoria usada para limitar solicitudes repetidas.
    private Instant createdAt;
    // El bloqueo del repositorio y esta marca impiden reutilizar el mismo enlace.
    private Instant consumedAt;
}
