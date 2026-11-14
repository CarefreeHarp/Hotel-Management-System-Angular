package com.example.demo.dto.request;

import com.example.demo.entities.RoomType;

/**
 * Transporta solo el identificador del tipo de habitación elegido.
 * La entidad creada es una referencia de entrada. El servicio comprueba y resuelve el tipo persistido.
 */
public record RoomTypeReferenceDTO(Integer roomTypeId) {
    public RoomType toRoomType() {
        return RoomType
            .builder()
            .roomTypeId(roomTypeId)
            .build();
    }
}
