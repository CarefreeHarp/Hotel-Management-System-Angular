package com.example.demo.dto.request;

import com.example.demo.entities.Reservation;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

/**
 * Recibe los cambios que puede solicitar el cliente sobre su estancia y servicios.
 * El servicio conserva el tipo de habitación y el estado tras comprobar la pertenencia y las reglas de edición.
 */
public record ReservationClientUpdateRequestDTO(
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
    List<ServiceReferenceDTO> services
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
        return reservation;
    }
}
