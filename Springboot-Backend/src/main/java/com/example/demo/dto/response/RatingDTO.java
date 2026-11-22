package com.example.demo.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.example.demo.entities.Rating;
import java.time.LocalDateTime;

/** Calificación de una estancia tal como la muestran la tarjeta de la reserva y su detalle. */
@JsonInclude(JsonInclude
    .Include
    .NON_NULL)
public record RatingDTO(
    Integer score,
    String comment,
    LocalDateTime createdAt
) {
    public static RatingDTO fromRating(Rating rating) {
        return new RatingDTO(
            rating.getScore(),
            rating.getComment(),
            rating.getCreatedAt()
        );
    }
}
