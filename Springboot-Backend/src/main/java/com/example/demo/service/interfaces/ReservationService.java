package com.example.demo.service.interfaces;

import com.example.demo.dto.response.ReservationDTO;
import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.dto.response.RoomTypeListDTO;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Reservation;
import java.time.LocalDate;
import java.util.List;

/**
 * Contrato de consulta y administración de reservas existentes. Recibe la
 * entidad en edición y devuelve los modelos de lectura usados por las pantallas.
 */
public interface ReservationService {
    /** Marca las estancias vencidas sin llegada. Conserva sus importes y devuelve la cantidad actualizada. */
    int markNoShows(LocalDate day);

    List<ReservationDTO> listReservations();

    List<ReservationDTO> listByClient(Integer clientId);

    ReservationDTO findDetail(Integer reservationId);

    int clearClient(Integer clientId);

    /**
     * El titular corrigió su país de origen: en sus estancias sin terminar, los huéspedes contados con
     * el país anterior pasan al nuevo. Las estancias terminadas o canceladas conservan su dato.
     */
    void moveHolderCountry(Integer clientId, String previousCountry, String currentCountry);

    long countByRoom(Integer roomId);

    long countByService(Integer serviceId);

    /** Actualiza estancia, servicios y estado junto con el folio en una sola transacción. */
    void updateReservation(Integer reservationId, Reservation reservation);

    /** Edita la estancia del cliente sin aceptar cambios de dueño ni de estado desde el cuerpo. */
    void updateClientReservation(Integer reservationId, Integer clientId, Reservation reservation);

    /** Lista tipos disponibles al cambiar una reserva propia. La consulta no aparta una habitación. */
    List<RoomTypeListDTO> listClientEditRoomTypes(
        Integer reservationId,
        Integer clientId,
        LocalDate checkIn,
        LocalDate checkOut,
        Integer guests
    );

    /** Añade un pago CARD validado y devuelve el saldo actualizado. */
    ReservationDetailDTO addClientPayment(Integer reservationId, Integer clientId, Payment payment);

    /** Registra efectivo recibido por un operario existente y devuelve el saldo actualizado. */
    ReservationDetailDTO addOperatorCashPayment(Integer reservationId, Integer operatorId, Payment payment);

    /**
     * Cancela reserva y folio, reembolsa el pagado neto y conserva estancia, cargos y pagos.
     * byHotel indica si canceló el personal: el aviso al cliente y a recepción depende de ello.
     */
    void cancelReservation(Integer reservationId, boolean byHotel);

    /** Check-in del tablero: la reserva confirmada queda CHECKED_IN y su habitación OCCUPIED. */
    void checkIn(Integer reservationId);

    /** Check-out del tablero con saldo cero: la reserva queda CHECKED_OUT y su habitación en limpieza. */
    void checkOut(Integer reservationId);

    /** Elimina una reserva después de retirar pagos, cargos y folio. */
    void deleteReservation(Integer reservationId);

    /** Devuelve el historial del cliente con cargos, pagos y saldo por reserva. */
    List<ReservationDetailDTO> listClientHistory(Integer clientId);

    /** Consulta la estancia y los detalles financieros de una reserva. */
    ReservationDetailDTO readReservationDetails(Integer reservationId);
}
