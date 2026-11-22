package com.example.demo.dto.request;

import com.example.demo.entities.Room;

/**
 * Representa el tipo solicitado mediante la forma anidada del contrato de reserva.
 * El identificador de habitación es opcional. La asignación aleatoria se pide de forma explícita.
 */
public record BookingRoomReferenceDTO(
    RoomTypeReferenceDTO roomType,
    Integer roomId,
    Boolean automaticAssignment
) {
    public Room toRoom() {
        Room room = new Room();
        room.setRoomId(roomId);
        if (roomType != null) {
            room.setRoomType(roomType.toRoomType());
        }
        return room;
    }
}
