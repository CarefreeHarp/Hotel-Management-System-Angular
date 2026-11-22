package com.example.demo.dto.request;

import com.example.demo.entities.Rating;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Estrellas y comentario que envía el cliente. La reserva y la fecha las fija el servidor. */
public record RatingRequestDTO(
    @NotNull(message = "Choose a score from 1 to 5.")
    @Min(
        value = 1,
        message = "The score must be between 1 and 5."
    )
    @Max(
        value = 5,
        message = "The score must be between 1 and 5."
    )
    Integer score,
    @Size(
        max = 500,
        message = "The comment cannot exceed 500 characters."
    )
    String comment
) {
    public Rating toRating() {
        return Rating
            .builder()
            .score(score)
            .comment(comment)
            .build();
    }
}
