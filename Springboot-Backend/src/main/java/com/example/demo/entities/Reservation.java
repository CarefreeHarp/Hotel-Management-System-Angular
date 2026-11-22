package com.example.demo.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.example.demo.entities.enums.ReservationStatus;
import com.fasterxml.jackson.annotation.JsonCreator;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@Entity
@Table(name = "reservation")
// Los DTO usan el constructor vacío y el servicio asigna los campos calculados.
@NoArgsConstructor(onConstructor_ = @JsonCreator)
@AllArgsConstructor
@Builder
@ToString(exclude = { "client", "room", "services", "guestOrigins" })
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "reservation_id")
    // Identificador de la reserva. Restricciones: Clave primaria única y autogenerada.
    private Integer reservationId;
    @Column(name = "reservation_code", nullable = false, unique = true, length = 30)
    // Código único de la reserva. Restricciones: No admite null en la base de datos. Valor único. Columna de máximo 30 caracteres.
    private String reservationCode;
    @Column(name = "check_in_date", nullable = false)
    @NotNull(message = "Choose a check-in date.")
    // Fecha programada de llegada. Restricciones: Obligatoria. Al reservar no puede ser pasada ni estar a más de dos años.
    private LocalDate checkInDate;
    @Column(name = "check_out_date", nullable = false)
    @NotNull(message = "Choose a check-out date.")
    // Fecha programada de salida. Restricciones: Obligatoria. Posterior a la llegada. Estancia de máximo 90 noches.
    private LocalDate checkOutDate;
    @Column(name = "guest_count", nullable = false)
    @NotNull(message = "Enter the number of guests.")
    @Min(value = 1, message = "Enter at least one guest.")
    // Cantidad de huéspedes de la reserva. Restricciones: Obligatoria. Al menos 1 y sin superar la capacidad del tipo de habitación.
    private Integer guestCount;
    @Column(name = "nightly_price", nullable = false, precision = 10, scale = 2)
    // Tarifa acordada por noche. Restricciones: No admite null en la base de datos. Columna decimal de precisión 10 y escala 2.
    private BigDecimal nightlyPrice;

    // Beneficio histórico fijado por el servidor al crear. No depende de una suscripción posterior.
    @Column(name = "discount_applied", nullable = false)
    private boolean discountApplied;

    // Total final contratado y persistido. Pagos, saldos y reembolsos usan este importe.
    @Column(name = "total", nullable = false, precision = 14, scale = 2)
    private BigDecimal total;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    // Estado actual de la reserva. Restricciones: No admite null en la base de datos. Enum PENDING, CONFIRMED, CHECKED_IN, CHECKED_OUT o CANCELLED.
    private ReservationStatus status;
    @Column(name = "created_at", nullable = false)
    // Fecha y hora de creación. Restricciones: No admite null en la base de datos.
    private LocalDateTime createdAt;
    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "client_id")
    // Cliente que realizó la reserva. Restricciones: Se recibe clientId en el flujo. Las respuestas usan DTO. Admite null: al borrar el cliente la reserva queda sin cliente.
    private Client client;
    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "room_id")
    // Habitación asignada. Restricciones: El flujo recibe roomType.roomTypeId y el backend asigna una habitación. Las respuestas usan DTO. Una habitación con reservas no se borra, se puede desactivar.
    private Room room;
    @JsonIgnore
    @ManyToMany
    @JoinTable(name = "reservation_service", joinColumns = @JoinColumn(name = "reservation_id"), inverseJoinColumns = @JoinColumn(name = "service_id"))
    @EqualsAndHashCode.Exclude
    @Builder.Default
    // Servicios contratados con la reserva. Restricciones: El flujo recibe serviceId. Las respuestas usan DTO. Un servicio con reservas no se borra, se desactiva.
    private List<Service> services = new ArrayList<>();

    @JsonIgnore
    @ElementCollection
    @CollectionTable(name = "reservation_guest_origin", joinColumns = @JoinColumn(name = "reservation_id"))
    @MapKeyColumn(name = "country_code", length = 2)
    @Column(name = "guests", nullable = false)
    @EqualsAndHashCode.Exclude
    @Builder.Default
    // Huéspedes por país de origen (ISO 3166-1 alfa-2, ZZ = sin informar). Restricciones: la suma es guestCount.
    // Una fila por país: la clave (reservation_id, country_code) impide repetir un país en la misma reserva.
    // Al reservar, todos toman el país del titular. Se modifica con GuestOrigins y nunca sale en el JSON.
    private Map<String, Integer> guestOrigins = new HashMap<>();

    @Transient
    // Pago inicial opcional del flujo de reserva. Solo entrada, no es una columna.
    private Payment initialPayment;

    /** Guarda solo el total final. El importe sin descuento es una entrada de cálculo, no un atributo persistido. */
    public void updateTotal(BigDecimal original) {
        // HALF_UP conserva dos decimales y redondea el empate hacia arriba en estos importes no negativos.
        BigDecimal roundedOriginal = original.setScale(2, RoundingMode.HALF_UP);
        total = discountedTotal(roundedOriginal, discountApplied);
    }

    /** Multiplica el importe original por 0,80, sin volver a descontar un total ya reducido. */
    public static BigDecimal discountedTotal(BigDecimal original, boolean discountApplied) {
        return original
            .multiply(discountApplied ? new BigDecimal("0.80") : BigDecimal.ONE)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /** JPA llama este método antes de persistir una entidad nueva: completa los datos derivados que falten. */
    @PrePersist
    private void beforeInsert() {
        initializeTotal();
        initializeGuestOrigins();
    }

    /** Los datos iniciales y fixtures directos también deben guardar el total final antes del INSERT. */
    private void initializeTotal() {
        // JPA llama este método antes de persistir una entidad nueva. Respeta los totales ya calculados por el servicio.
        if (total == null) {
            BigDecimal original = nightlyPrice.multiply(BigDecimal.valueOf(
                    ChronoUnit
                        .DAYS
                        .between(checkInDate, checkOutDate)));
            for (Service service : services) {
                original = original.add(service.getPrice());
            }
            updateTotal(original);
        }
    }

    /**
     * Una reserva guardada sin desglose (ejemplos históricos o fixtures directos) cuenta a todos sus
     * huéspedes como «sin informar». El flujo de reserva ya trae el país del titular.
     */
    private void initializeGuestOrigins() {
        if (guestOrigins == null) {
            guestOrigins = new HashMap<>();
        }
        if (guestOrigins.isEmpty() && guestCount != null) {
            guestOrigins.put(Client.UNKNOWN_COUNTRY, guestCount);
        }
    }
}
