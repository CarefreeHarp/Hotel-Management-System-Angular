package com.example.demo.controller;

import com.example.demo.dto.response.PublicReviewsDTO;
import com.example.demo.service.RatingService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Reseñas de los huéspedes. Las calificaciones se envían desde la reserva: POST /reservations/{id}/rating. */
@RestController
@RequestMapping("/ratings")
public class RatingController {

    private final RatingService ratings;

    public RatingController(RatingService ratings) {
        this.ratings = ratings;
    }

    @GetMapping("/public")
    @Operation(
        summary = "Consultar las reseñas públicas",
        description = "Pública. Devuelve el promedio y el total de todas las calificaciones y las seis más recientes con comentario, con el nombre del huésped abreviado."
    )
    public PublicReviewsDTO readPublicReviews() {
        return ratings.publicReviews();
    }
}
