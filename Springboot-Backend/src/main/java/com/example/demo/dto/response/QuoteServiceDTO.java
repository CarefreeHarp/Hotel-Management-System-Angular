package com.example.demo.dto.response;

import com.example.demo.entities.Service;
import java.math.BigDecimal;

/** Identifica y valora un servicio seleccionado en la cotización. */
public record QuoteServiceDTO(
    Integer serviceId,
    String name,
    BigDecimal price
) {
    public static QuoteServiceDTO fromService(Service service) {
        return new QuoteServiceDTO(
            service.getServiceId(),
            service.getName(),
            service.getPrice()
        );
    }
}
