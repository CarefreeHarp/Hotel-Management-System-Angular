package com.example.demo.dto.response;

import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Tablero del operario para la fecha del servidor. Las salidas pendientes son los
 * alojados cuya salida es hoy o ya pasó, por eso también aparecen en inHouse.
 */
public record FrontDeskBoardDTO(
    LocalDate date,
    List<StayDTO> arrivals,
    List<StayDTO> inHouse,
    List<StayDTO> departures,
    List<RoomToPrepareDTO> rooms
) {
    // El saldo se calcula igual que en el detalle de la reserva: total menos pagado neto.
    public record StayDTO(
        Integer reservationId,
        String reservationCode,
        Integer clientId,
        String guestName,
        Integer guestCount,
        LocalDate checkInDate,
        LocalDate checkOutDate,
        ReservationStatus status,
        Integer roomNumber,
        String roomTypeName,
        RoomStatus roomStatus,
        BigDecimal balance
    ) {
        /** Recibe el saldo calculado por facturación para mantener una sola regla de cobro. */
        public static StayDTO fromReservation(
            Reservation reservation,
            BigDecimal balance
        ) {
            Room room = reservation.getRoom();
            boolean hasClient = reservation.getClient() != null;
            return new StayDTO(
                reservation.getReservationId(),
                reservation.getReservationCode(),
                hasClient ? reservation
                    .getClient()
                    .getClientId() : null,
                hasClient ? reservation
                    .getClient()
                    .getName() + " " + reservation
                    .getClient()
                    .getLastName() : null,
                reservation.getGuestCount(),
                reservation.getCheckInDate(),
                reservation.getCheckOutDate(),
                reservation.getStatus(),
                room == null ? null : room.getNumber(),
                room == null ? null : room
                    .getRoomType()
                    .getName(),
                room == null ? null : room.getStatus(),
                balance
            );
        }
    }

    // arrivalExpected marca las habitaciones asignadas a una llegada que aún no hizo check-in.
    public record RoomToPrepareDTO(
        Integer roomId,
        Integer number,
        Integer floor,
        String roomTypeName,
        RoomStatus status,
        boolean arrivalExpected
    ) {
        public static RoomToPrepareDTO fromRoom(
            Room room,
            boolean arrivalExpected
        ) {
            return new RoomToPrepareDTO(
                room.getRoomId(),
                room.getNumber(),
                room.getFloor(),
                room
                    .getRoomType()
                    .getName(),
                room.getStatus(),
                arrivalExpected
            );
        }
    }
}
