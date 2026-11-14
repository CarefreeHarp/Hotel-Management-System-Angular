package com.example.demo.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.example.demo.entities.Subscription;
import com.example.demo.entities.enums.SubscriptionStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Estado actual sin datos de tarjeta. Una fecha límite solo existe durante el atraso. */
@JsonInclude(JsonInclude
    .Include
    .NON_NULL)
public record SubscriptionDetailDTO(
    Integer clientId,
    LocalDate renewalDate,
    SubscriptionStatus status,
    BigDecimal price,
    LocalDateTime cancellationAt
) {
    public static SubscriptionDetailDTO fromSubscription(
        Subscription subscription,
        BigDecimal price
    ) {
        // La fecha de renovación sigue siendo la impagada en DELAYED. Su medianoche más tres días fija el plazo exacto.
        LocalDateTime cancellationAt = subscription.getStatus() == SubscriptionStatus.DELAYED
                ? subscription
                    .getRenewalDate()
                    .plusDays(3)
                    .atStartOfDay() : null;
        return new SubscriptionDetailDTO(
            subscription
                .getClient()
                .getClientId(),
            subscription.getRenewalDate(),
            subscription.getStatus(),
            price,
            cancellationAt
        );
    }
}
