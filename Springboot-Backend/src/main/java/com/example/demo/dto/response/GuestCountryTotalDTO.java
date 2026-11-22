package com.example.demo.dto.response;

/**
 * Total de huéspedes de un país (ISO 3166-1 alfa-2, ZZ = sin informar). Uso interno del servidor:
 * la respuesta pública solo publica los códigos de los países, nunca las cantidades.
 */
public record GuestCountryTotalDTO(String countryCode, Long guests) { }
