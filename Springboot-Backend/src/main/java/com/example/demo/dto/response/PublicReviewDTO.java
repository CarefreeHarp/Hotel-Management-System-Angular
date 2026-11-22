package com.example.demo.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.example.demo.entities.Client;
import com.example.demo.entities.Rating;
import com.example.demo.entities.Reservation;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Reseña visible sin sesión en la landing. Solo lleva el nombre con la inicial del apellido: nunca el
 * correo, el documento, el código de la reserva ni otros datos del cliente.
 */
@JsonInclude(JsonInclude
    .Include
    .NON_NULL)
public record PublicReviewDTO(
    String guestName,
    Integer score,
    String comment,
    LocalDate stayDate,
    String roomTypeName,
    LocalDateTime createdAt
) {
    public static PublicReviewDTO fromRating(Rating rating) {
        Reservation reservation = rating.getReservation();
        return new PublicReviewDTO(
            guestName(reservation.getClient()),
            rating.getScore(),
            rating.getComment(),
            reservation.getCheckOutDate(),
            reservation.getRoom() == null || reservation
                .getRoom()
                .getRoomType() == null ? null : reservation
                .getRoom()
                .getRoomType()
                .getName(),
            rating.getCreatedAt()
        );
    }

    // "Emma T.". Si el cliente se eliminó, la reseña queda sin nombre y Angular muestra "Huésped".
    private static String guestName(Client client) {
        if (client == null || client.getName() == null) {
            return null;
        }
        String lastName = client.getLastName();
        return lastName == null || lastName.isBlank()
            ? client.getName()
            : client.getName() + " " + lastName.charAt(0) + ".";
    }
}
