package com.example.demo.dto.request;

import com.example.demo.entities.Room;
import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.entities.enums.RoomStatus;
import jakarta.validation.constraints.NotNull;

/** Solo describe los estados editables de una unidad del inventario fijo. */
public record RoomRequestDTO(
    @NotNull(message = "Select the room status.")
    RoomStatus status,
    @NotNull(message = "Select the activation status.")
    ActivationStatus activationStatus
) {
    public Room toRoom() {
        Room room = new Room();
        room.setStatus(status);
        room.setActivationStatus(activationStatus);
        return room;
    }
}
