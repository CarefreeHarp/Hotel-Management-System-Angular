package com.example.demo.entities;

import com.example.demo.entities.enums.ChatSender;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * Mensaje del chat entre un operario y el administrador a su cargo. La conversación pertenece al
 * operario: si cambia de administrador, el nuevo ve todo el historial con el nombre de quien escribió.
 * La foto, si la hay, se guarda aparte en ChatPhoto para no leer sus bytes al listar mensajes.
 */
@Data
@Entity
@Table(
    name = "chat_message",
    // Cada lectura filtra por operario y avanza por id: el índice evita recorrer los chats de los demás.
    indexes = @Index(name = "idx_chat_message_operator", columnList = "operator_id, chat_message_id")
)
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "operator")
public class ChatMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "chat_message_id")
    // Identificador del mensaje: clave primaria autogenerada. También ordena la conversación.
    private Integer chatMessageId;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "operator_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    // Operario de la conversación. Obligatorio. Los mensajes se borran junto con el operario.
    private Operator operator;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    // Lado que lo envió. Obligatorio. ADMIN u OPERATOR.
    private ChatSender sender;

    @Column(name = "sender_user_id")
    // Cuenta que lo escribió, sin clave foránea: distingue al administrador actual de uno anterior.
    private Integer senderUserId;

    @Column(name = "sender_name", nullable = false, length = 125)
    // Copia del nombre de quien escribió. Se conserva aunque cambie el administrador a cargo.
    private String senderName;

    @Column(length = 1000)
    // Texto del mensaje. Máximo 1000 caracteres. Es nulo en una foto sin pie.
    private String body;

    @Column(name = "photo_type", length = 20)
    // Tipo de la foto adjunta, image/jpeg o image/png. Es nulo si el mensaje no tiene foto.
    private String photoType;

    @Column(name = "photo_width")
    // Ancho en píxeles de la foto. Angular reserva el espacio antes de descargarla.
    private Integer photoWidth;

    @Column(name = "photo_height")
    // Alto en píxeles de la foto.
    private Integer photoHeight;

    @Column(name = "sent_at", nullable = false)
    // Fecha de envío obligatoria, tomada del reloj de la aplicación.
    private LocalDateTime sentAt;

    @Column(name = "read_at")
    // Fecha en que el otro lado abrió la conversación. Es nula mientras no lo ha visto.
    private LocalDateTime readAt;

    @Column(nullable = false)
    // Corazón del destinatario. Solo quien recibió el mensaje puede ponerlo o quitarlo.
    private boolean hearted;
}
