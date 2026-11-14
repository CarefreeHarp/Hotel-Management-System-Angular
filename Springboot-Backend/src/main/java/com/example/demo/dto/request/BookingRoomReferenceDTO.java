package com.example.demo.dto.request;

import com.example.demo.entities.Room;

/**
 * Representa el tipo solicitado mediante la forma anidada del contrato de reserva.
 * La habitación convertida solo contiene esa referencia. El servicio asigna una habitación física disponible.
 */
public record BookingRoomReferenceDTO(RoomTypeReferenceDTO roomType) {
    public Room toRoom() {
        Room room = new Room();
        if (roomType != null) {
            room.setRoomType(roomType.toRoomType());
        }
        return room;
    }
}
