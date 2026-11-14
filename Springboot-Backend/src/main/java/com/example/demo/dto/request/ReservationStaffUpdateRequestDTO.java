package com.example.demo.dto.request;

import com.example.demo.entities.Reservation;
import com.example.demo.entities.enums.ReservationStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

/**
 * Recibe la estancia, el tipo de habitación y el estado seleccionados por el personal.
 * El servicio valida la transición y conserva los precios históricos que corresponden.
 */
public record ReservationStaffUpdateRequestDTO(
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
    BookingRoomReferenceDTO room,
    ReservationStatus status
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
        reservation.setStatus(status);
        return reservation;
    }
}
