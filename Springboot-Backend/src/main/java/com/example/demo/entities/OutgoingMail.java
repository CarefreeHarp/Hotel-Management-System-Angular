package com.example.demo.entities;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

/** Cola persistente: el correo se confirma junto al registro o reserva que lo origina. */
@Entity
@Getter @Setter @NoArgsConstructor
public class OutgoingMail {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private String recipient;
    @Column(nullable = false) private String subject;
    @Lob @Column(nullable = false) private String body;
    @Lob private byte[] attachment;
    private String attachmentName;
    private Instant expiresAt;
    private Instant sentAt;
    private int attempts;
    @Column(nullable = false) private Instant nextAttemptAt = Instant.now();
}
