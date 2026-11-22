package com.example.demo.dto.response;

import java.util.List;

/**
 * Respuesta pública del mapa de la landing: solo los códigos ISO 3166-1 alfa-2 de los países
 * representados, en orden alfabético. No lleva cantidades, nombres, fechas ni datos de reservas.
 */
public record GuestCountriesDTO(List<String> countries) { }
