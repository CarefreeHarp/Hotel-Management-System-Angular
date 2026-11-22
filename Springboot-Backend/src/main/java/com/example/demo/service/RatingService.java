package com.example.demo.service;

import com.example.demo.dto.response.PublicReviewDTO;
import com.example.demo.dto.response.PublicReviewsDTO;
import com.example.demo.dto.response.RatingDTO;
import com.example.demo.entities.Rating;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.repository.RatingRepository;
import com.example.demo.repository.ReservationRepository;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Calificaciones de estancias terminadas. Una por reserva, guardada con la fecha del reloj de la aplicación. */
@Service
@Transactional
public class RatingService {
    // Tarjetas de reseñas en la landing: dos filas de tres en escritorio.
    private static final int PUBLIC_REVIEWS = 6;
    private final RatingRepository ratings;
    private final ReservationRepository reservations;
    private final TimeService time;

    public RatingService(RatingRepository ratings, ReservationRepository reservations, TimeService time) {
        this.ratings = ratings;
        this.reservations = reservations;
        this.time = time;
    }

    /**
     * Bloquea la reserva para que dos envíos simultáneos no creen dos calificaciones. Solo el
     * dueño califica y solo después del check-out. El comentario vacío se guarda como ausente.
     */
    public RatingDTO rate(Integer reservationId, Integer clientId, Rating input) {
        Reservation reservation = reservations
            .lockForEditing(reservationId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation not found."));
        if (reservation.getClient() == null || !reservation
            .getClient()
            .getClientId()
            .equals(clientId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation not found for this client.");
        }
        if (reservation.getStatus() != ReservationStatus.CHECKED_OUT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only completed stays can be rated.");
        }
        if (ratings.existsByReservation_ReservationId(reservationId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This stay has already been rated.");
        }
        String comment = input.getComment() == null || input
            .getComment()
            .isBlank() ? null : input
            .getComment()
            .trim();
        Rating rating = ratings.save(Rating
            .builder()
            .reservation(reservation)
            .score(input.getScore())
            .comment(comment)
            .createdAt(time.getCurrentDateTime())
            .build());
        return RatingDTO.fromRating(rating);
    }

    /**
     * Resumen para la landing: promedio y total de todas las calificaciones, y las más recientes con
     * comentario. Se redondea el promedio a un decimal, igual que se muestra.
     */
    @Transactional(readOnly = true)
    public PublicReviewsDTO publicReviews() {
        Double average = ratings.averageScore();
        List<PublicReviewDTO> recent = ratings
            .findRecentWithComment(PageRequest.of(0, PUBLIC_REVIEWS))
            .stream()
            .map(PublicReviewDTO::fromRating)
            .toList();
        return new PublicReviewsDTO(
            average == null ? null : Math.round(average * 10) / 10.0,
            ratings.count(),
            recent
        );
    }
}
