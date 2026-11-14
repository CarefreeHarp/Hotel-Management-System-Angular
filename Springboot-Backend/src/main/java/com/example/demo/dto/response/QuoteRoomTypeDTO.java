package com.example.demo.dto.response;

import com.example.demo.entities.RoomType;
import java.math.BigDecimal;

/** Datos del tipo necesarios en el resumen de la cotización. */
public record QuoteRoomTypeDTO(
    String name,
    BigDecimal nightlyPrice,
    String mainPhoto
) {
    public static QuoteRoomTypeDTO fromRoomType(RoomType roomType) {
        return new QuoteRoomTypeDTO(
            roomType.getName(),
            roomType.getNightlyPrice(),
            roomType.getMainPhoto()
        );
    }
}
