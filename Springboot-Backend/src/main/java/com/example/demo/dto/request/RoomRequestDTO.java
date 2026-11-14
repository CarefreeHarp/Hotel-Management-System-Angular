package com.example.demo.dto.request;

import com.example.demo.entities.Room;
import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.entities.enums.RoomStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * Recibe los datos editables de una habitación y una referencia al tipo elegido.
 * El servicio resuelve el tipo y comprueba el número y las restricciones de activación.
 */
@Data
public class RoomRequestDTO {
    @NotNull(message = "Enter the room number.")
    @Min(
        value = 1,
        message = "The room number must be at least 1."
    )
    @Max(
        value = 9999,
        message = "The room number cannot exceed 9999."
    )
    private Integer number;

    @NotNull(message = "Enter the floor.")
    @Min(
        value = 0,
        message = "The floor cannot be negative."
    )
    @Max(
        value = 200,
        message = "The floor cannot exceed 200."
    )
    private Integer floor;

    @NotNull(message = "Select the room status.")
    private RoomStatus status;

    @NotNull(message = "Select a room type.")
    private RoomTypeReferenceDTO roomType;

    @NotNull(message = "Select the activation status.")
    private ActivationStatus activationStatus = ActivationStatus.ACTIVE;

    public Room toRoom() {
        Room entity = new Room();
        entity.setNumber(number);
        entity.setFloor(floor);
        entity.setStatus(status);
        if (roomType != null) {
            entity.setRoomType(roomType.toRoomType());
        }
        entity.setActivationStatus(activationStatus);
        return entity;
    }
}
