package com.example.demo.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.entities.enums.NotificationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * Aviso dentro de la web para una cuenta. Guarda el tipo y los datos del hecho, no el texto:
 * Angular lo traduce al idioma de la interfaz. Los avisos de un rol se copian a cada cuenta
 * de ese rol para que cada persona marque sus propias lecturas.
 */
@Data
@Entity
@Table(name = "notification")
@NoArgsConstructor
@AllArgsConstructor
// toBuilder copia el borrador de un aviso para cada cuenta que lo recibe.
@Builder(toBuilder = true)
@ToString(exclude = "user")
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_id")
    // Identificador de la notificación: clave primaria autogenerada.
    private Integer notificationId;

    @JsonIgnore
    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    // Cuenta que la recibe. Obligatoria. Se borra junto con la cuenta.
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    // Área donde se muestra. Obligatoria. Enum CLIENT, OPERATOR, JANITOR, LABORER o ADMIN.
    private NotificationAudience audience;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    // Hecho que la originó. Obligatorio. Angular elige el título y el mensaje con este valor.
    private NotificationType type;

    @Column(name = "reservation_id")
    // Reserva relacionada, sin clave foránea: el aviso de una reserva eliminada se conserva.
    private Integer reservationId;

    @Column(name = "reservation_code", length = 30)
    // Copia del código visible de la reserva. Se muestra aunque la reserva ya no exista.
    private String reservationCode;

    @Column(name = "operator_id")
    // Operario relacionado, sin clave foránea. Lo usan los avisos de administración.
    private Integer operatorId;

    @Column(name = "room_number")
    // Número físico de la habitación cuando el aviso se refiere a ella.
    private Integer roomNumber;

    @Column(name = "person_name", length = 125)
    // Huésped u operario mencionado en el mensaje.
    private String personName;

    @Column(precision = 14, scale = 2)
    // Importe del pago, del reembolso o de la mensualidad cuando corresponde.
    private BigDecimal amount;

    @Column(precision = 14, scale = 2)
    // Saldo pendiente de la reserva después del hecho, cuando el mensaje lo menciona.
    private BigDecimal balance;

    @Column(name = "event_date")
    // Fecha que menciona el mensaje: llegada, renovación o plazo de pago.
    private LocalDateTime eventDate;

    @Column(length = 500)
    // Dato adicional: servicios añadidos, motivo del reembolso o correo por confirmar.
    private String detail;

    @Column(name = "created_at", nullable = false)
    // Fecha de creación obligatoria, tomada del reloj de la aplicación.
    private LocalDateTime createdAt;

    @Column(name = "read_at")
    // Fecha en que la cuenta la marcó como leída. Es nula mientras sigue pendiente.
    private LocalDateTime readAt;
}
