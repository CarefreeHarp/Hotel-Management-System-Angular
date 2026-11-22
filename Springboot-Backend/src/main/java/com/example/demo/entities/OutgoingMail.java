package com.example.demo.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Cola persistente: el correo se confirma junto al registro o reserva que lo origina. */
@Entity
@Getter @Setter @NoArgsConstructor
public class OutgoingMail {
    // Identificador generado de cada mensaje encolado.
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    // Dirección obligatoria a la que se enviará el mensaje.
    @Column(nullable = false) private String recipient;
    // Asunto obligatorio que se conserva después del envío.
    @Column(nullable = false) private String subject;
    // Contenido obligatorio que se vacía después del envío exitoso.
    @Lob @Column(nullable = false) private String body;
    // PDF opcional que se elimina de la fila después del envío exitoso.
    @Lob private byte[] attachment;
    // Nombre opcional del adjunto utilizado por el correo.
    private String attachmentName;
    // Fecha real opcional que impide enviar enlaces caducados.
    private Instant expiresAt;
    // Fecha real del envío exitoso. Es nula mientras esté pendiente.
    private Instant sentAt;
    // Número de intentos fallidos usados para limitar los reintentos.
    private int attempts;
    // Fecha real obligatoria a partir de la cual puede intentarse el envío.
    @Column(nullable = false) private Instant nextAttemptAt = Instant.now();
}
