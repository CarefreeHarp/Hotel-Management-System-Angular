package com.example.demo.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.example.demo.entities.enums.SubscriptionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@Entity
@Table(name = "subscriptions")
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "client")
public class Subscription {
    // Identificador autogenerado. Al cancelar se desvinculan los folios y se conservan sus datos financieros.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "subscription_id")
    private Integer subscriptionId;

    // Un cliente existente solo puede tener una suscripción. No se guarda una bandera premium duplicada.
    @JsonIgnore
    @OneToOne(optional = false)
    @JoinColumn(name = "client_id", nullable = false, unique = true)
    private Client client;

    // Vencimiento a medianoche. En DELAYED conserva el día impagado hasta pagar o cumplir 72 horas.
    @Column(name = "renewal_date", nullable = false)
    private LocalDate renewalDate;

    // UP_TO_DATE o DELAYED. Ambos mantienen el beneficio mientras exista esta fila.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SubscriptionStatus status;

    // Identificador de Wompi. Puede faltar en planes anteriores y cuentas de demostración.
    @Column(name = "wompi_payment_source_id")
    private Long wompiPaymentSourceId;
}
