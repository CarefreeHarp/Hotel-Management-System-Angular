package com.example.demo.dto.response;

import com.example.demo.entities.enums.DecorationMotif;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;

/**
 * El progreso se calcula sobre tiempo virtual. El error no revela detalles de persistencia.
 * holiday es la festividad pública de la fecha hotelera: la portada anónima no recibe nada personal.
 */
@JsonInclude(JsonInclude
    .Include
    .NON_NULL)
public record TimeStateDTO(
    LocalDateTime currentDateTime,
    LocalDateTime targetDateTime,
    boolean advancing,
    double progress,
    String error,
    DecorationMotif holiday
) {
    public TimeStateDTO withHoliday(DecorationMotif value) {
        return new TimeStateDTO(currentDateTime, targetDateTime, advancing, progress, error, value);
    }
}
