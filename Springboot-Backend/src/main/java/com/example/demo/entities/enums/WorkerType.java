package com.example.demo.entities.enums;

/**
 * Oficio del trabajador. Cada uno atiende las habitaciones de un solo estado:
 * el janitor las que están en limpieza y el laborer las que están en mantenimiento.
 */
public enum WorkerType {
    JANITOR(RoomStatus.CLEANING),
    LABORER(RoomStatus.MAINTENANCE);

    private final RoomStatus roomStatus;

    WorkerType(RoomStatus roomStatus) {
        this.roomStatus = roomStatus;
    }

    /** Estado de las habitaciones que ve este tipo de trabajador en su portal. */
    public RoomStatus getRoomStatus() {
        return roomStatus;
    }
}
