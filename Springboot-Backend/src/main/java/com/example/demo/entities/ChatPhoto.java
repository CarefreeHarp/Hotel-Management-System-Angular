package com.example.demo.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * Bytes de la foto de un mensaje. Se guardan en la base porque el disco del servidor de Render no
 * se conserva entre despliegues. Comparte la clave del mensaje y solo se lee al descargar la foto.
 */
@Data
@Entity
@Table(name = "chat_photo")
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = { "message", "data" })
public class ChatPhoto {
    // Tamaño máximo aceptado. Angular reduce la foto antes de enviarla, así que normalmente pesa mucho menos.
    public static final int MAX_BYTES = 2 * 1024 * 1024;

    @Id
    @Column(name = "chat_message_id")
    // Mismo identificador que el mensaje: una foto por mensaje.
    private Integer chatMessageId;

    @MapsId
    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "chat_message_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    // Mensaje al que pertenece. Se borra junto con él.
    private ChatMessage message;

    @Column(nullable = false, length = MAX_BYTES)
    // Contenido de la imagen. En PostgreSQL es bytea. Máximo 2 MB.
    private byte[] data;
}
