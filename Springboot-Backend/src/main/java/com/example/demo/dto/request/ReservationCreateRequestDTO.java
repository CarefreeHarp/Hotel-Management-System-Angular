package com.example.demo.dto.request;

import com.example.demo.entities.Reservation;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

/**
 * Recibe la estancia y las referencias necesarias para crear una reserva.
 * Los identificadores son entradas. El servicio comprueba los registros y asigna la habitación.
 * El pago inicial es opcional y sus datos de tarjeta solo se usan durante la operación.
 */
public record ReservationCreateRequestDTO(
    @NotNull(message = "Choose a check-in date.")
    LocalDate checkInDate,
    @NotNull(message = "Choose a check-out date.")
    LocalDate checkOutDate,
    @NotNull(message = "Enter the number of guests.")
    @Min(
        value = 1,
        message = "Enter at least one guest."
    )
    Integer guestCount,
    List<ServiceReferenceDTO> services,
    ClientReferenceDTO client,
    BookingRoomReferenceDTO room,
    CardPaymentRequestDTO initialPayment
) {
    public Reservation toReservation() {
        Reservation reservation = new Reservation();
        reservation.setCheckInDate(checkInDate);
        reservation.setCheckOutDate(checkOutDate);
        reservation.setGuestCount(guestCount);
        // Se conservan la lista ausente y sus elementos nulos para que el servicio aplique las mismas reglas de selección.
        if (services == null) {
            reservation.setServices(null);
        } else {
            // toList conserva los nulos y devuelve una lista no modificable. El servicio solo la recorre.
            reservation.setServices(
                services
                    .stream()
                    .map(service -> service == null ? null : service.toService())
                    .toList()
            );
        }
        if (room != null) {
            reservation.setRoom(room.toRoom());
        }
        if (client != null) {
            reservation.setClient(client.toClient());
        }
        if (initialPayment != null) {
            reservation.setInitialPayment(initialPayment.toPayment());
        }
        return reservation;
    }
}
