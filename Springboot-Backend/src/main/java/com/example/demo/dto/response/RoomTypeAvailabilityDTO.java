package com.example.demo.dto.response;

/** Tipo ofrecido para una estancia y cantidad de habitaciones físicas que cumplen esa búsqueda. */
public record RoomTypeAvailabilityDTO(
    RoomTypeListDTO roomType,
    int availableRooms
) {
}
