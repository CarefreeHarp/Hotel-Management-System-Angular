package com.example.demo.dto.response;

import java.math.BigDecimal;

/** Datos del plano y la disponibilidad de una unidad para la estancia solicitada. */
public record BookingFloorRoomDTO(
    Integer roomId,
    Integer number,
    Integer floor,
    Integer roomTypeId,
    String roomTypeName,
    BigDecimal nightlyPrice,
    Integer capacity,
    BigDecimal areaSquareMeters,
    Integer singleBeds,
    Integer doubleBeds,
    Integer bathrooms,
    Integer tvInches,
    boolean heldByClient,
    Availability availability
) {
    public enum Availability {
        AVAILABLE,
        INACTIVE,
        OCCUPIED,
        MAINTENANCE,
        INSUFFICIENT_CAPACITY
    }
}
