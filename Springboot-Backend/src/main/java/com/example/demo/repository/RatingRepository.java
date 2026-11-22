package com.example.demo.repository;

import com.example.demo.entities.Rating;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RatingRepository extends JpaRepository<Rating, Integer> {
    // Una estancia admite una sola calificación. El detalle de la reserva la muestra si existe.
    Optional<Rating> findByReservation_ReservationId(Integer reservationId);

    boolean existsByReservation_ReservationId(Integer reservationId);

    // Promedio de todas las calificaciones, con o sin comentario. Sin calificaciones devuelve null.
    @Query("select avg(r.score) from Rating r")
    Double averageScore();

    /**
     * Reseñas recientes con comentario para la landing. Trae en la misma consulta el cliente y el tipo
     * de habitación que muestra cada tarjeta. Pageable limita cuántas se leen.
     */
    @Query("""
        select r from Rating r
        join fetch r.reservation reservation
        left join fetch reservation.client
        left join fetch reservation.room room
        left join fetch room.roomType
        where r.comment is not null
        order by r.createdAt desc, r.ratingId desc
        """)
    List<Rating> findRecentWithComment(Pageable page);
}
