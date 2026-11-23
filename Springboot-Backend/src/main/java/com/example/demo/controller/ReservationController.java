package com.example.demo.controller;

import com.example.demo.security.ResourceAccessService;
import com.example.demo.dto.response.BookingQuoteDTO;
import com.example.demo.dto.response.RoomHoldDTO;
import com.example.demo.dto.request.RoomHoldRequestDTO;
import com.example.demo.dto.response.BookingFloorRoomDTO;
import com.example.demo.dto.response.ReservationDTO;
import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.dto.response.RoomTypeAvailabilityDTO;
import com.example.demo.dto.response.RoomTypeListDTO;
import com.example.demo.dto.request.ReservationCreateRequestDTO;
import com.example.demo.dto.request.ReservationStaffUpdateRequestDTO;
import com.example.demo.dto.request.ReservationClientUpdateRequestDTO;
import com.example.demo.dto.request.CashPaymentRequestDTO;
import com.example.demo.dto.request.RatingRequestDTO;
import com.example.demo.dto.response.RatingDTO;
import com.example.demo.service.BookingService;
import com.example.demo.service.RatingService;
import com.example.demo.service.ReservationPdfService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import com.example.demo.service.interfaces.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/reservations")
public class ReservationController {
    private final ResourceAccessService access;

    private final ReservationService reservationService;
    private final BookingService bookingService;
    private final ReservationPdfService pdfService;
    private final RatingService ratingService;

    public ReservationController(
        ReservationService reservationService,
        BookingService bookingService,
        ResourceAccessService access,
        ReservationPdfService pdfService,
        RatingService ratingService
    ) {
        this.access = access;
        this.reservationService = reservationService;
        this.bookingService = bookingService;
        this.pdfService = pdfService;
        this.ratingService = ratingService;
    }

    @GetMapping
    @Operation(summary = "Listar reservas", description = "Devuelve todas las reservas o solo las de un cliente si se envía clientId, con los datos que muestra su perfil.")
    public List<ReservationDTO> listReservations(
            @Parameter(description = "Optional client ID to filter the reservations", example = "1") @RequestParam(required = false) Integer clientId) {
        if (clientId == null) {
            access.requireStaff();
            return reservationService.listReservations();
        }
        access.requireClientOrStaff(clientId);
        return reservationService.listByClient(clientId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar una reserva")
    public ReservationDTO readReservation(
            @Parameter(description = "Generated resource ID", example = "1") @PathVariable Integer id) {
        access.requireReservationOrStaff(id);
        return reservationService.findDetail(id);
    }

    @GetMapping("/available-room-types")
    public List<RoomTypeAvailabilityDTO> listAvailableRoomTypes(
        @RequestParam LocalDate checkIn,
        @RequestParam LocalDate checkOut,
        @RequestParam Integer guests
    ) {
        return bookingService.listAvailableRoomTypes(
            checkIn,
            checkOut,
            guests
        );
    }

    @GetMapping("/quote")
    public BookingQuoteDTO readReservationQuote(
        @RequestParam Integer roomTypeId,
        @RequestParam LocalDate checkIn,
        @RequestParam LocalDate checkOut,
        @RequestParam Integer guests,
        @RequestParam(required = false) List<Integer> serviceIds,
        @RequestParam(required = false) Integer clientId
    ) {
        if (clientId != null) {
            access.requireOwnClient(clientId);
        }
        return bookingService.quoteReservation(
            roomTypeId,
            checkIn,
            checkOut,
            guests,
            serviceIds,
            clientId
        );
    }

    @GetMapping("/floor-rooms")
    public List<BookingFloorRoomDTO> listBookingFloorRooms(
        @RequestParam LocalDate checkIn,
        @RequestParam LocalDate checkOut,
        @RequestParam Integer guests,
        @RequestParam(required = false) Integer clientId
    ) {
        if (clientId != null) {
            access.requireOwnClient(clientId);
        }
        return bookingService.listFloorRooms(
            checkIn,
            checkOut,
            guests,
            clientId
        );
    }

    @PostMapping("/room-holds")
    public RoomHoldDTO retainRoom(@Valid @RequestBody RoomHoldRequestDTO request) {
        access.requireOwnClient(request.client().clientId());
        return bookingService.holdRoom(request);
    }

    @PostMapping
    public ReservationDetailDTO createReservation(@Valid @RequestBody ReservationCreateRequestDTO reservation) {
        if (reservation.client() != null && reservation.client().clientId() != null) {
            access.requireOwnClient(reservation.client().clientId());
        }
        if (reservation.initialPayment() != null) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Use Wompi to pay for a reservation."
            );
        }
        return bookingService.createReservation(
            reservation.toReservation(),
            reservation.room() != null && Boolean.TRUE.equals(reservation.room().automaticAssignment())
        );
    }

    @PutMapping("/{id}")
    public void updateReservation(
        @PathVariable Integer id,
        @Valid @RequestBody ReservationStaffUpdateRequestDTO reservation
    ) {
        reservationService.updateReservation(
            id,
            reservation.toReservation()
        );
    }

    // El JWT debe corresponder al dueño antes de excluir la reserva de la búsqueda.
    @GetMapping("/{id}/edit-room-types")
    public List<RoomTypeListDTO> listClientEditRoomTypes(
        @PathVariable Integer id,
        @RequestParam Integer clientId,
        @RequestParam LocalDate checkIn,
        @RequestParam LocalDate checkOut,
        @RequestParam Integer guests
    ) {
        access.requireOwnReservation(
            id,
            clientId
        );
        return reservationService.listClientEditRoomTypes(
            id,
            clientId,
            checkIn,
            checkOut,
            guests
        );
    }

    /** Cambia la estancia del cliente autenticado y ajusta el folio existente. */
    @PutMapping("/{id}/client")
    public void updateClientReservation(
        @PathVariable Integer id,
        @RequestParam Integer clientId,
        @Valid @RequestBody ReservationClientUpdateRequestDTO reservation
    ) {
        access.requireOwnReservation(id, clientId);
        reservationService.updateClientReservation(
            id,
            clientId,
            reservation.toReservation()
        );
    }

    /** El servidor fija CASH y relaciona el pago con el operario de la URL. */
    @PostMapping("/{id}/cash-payments")
    public ReservationDetailDTO addOperatorCashPayment(
        @PathVariable Integer id,
        @RequestParam Integer operatorId,
        @RequestBody CashPaymentRequestDTO payment
    ) {
        access.requireOwnOperator(operatorId);
        return reservationService.addOperatorCashPayment(
            id,
            operatorId,
            payment.toPayment()
        );
    }

    /** Cancela y reembolsa los pagos pendientes de devolución sin borrar el historial financiero. */
    @PutMapping("/{id}/cancel")
    public void cancelReservation(@PathVariable Integer id) {
        access.requireReservationOrStaff(id);
        reservationService.cancelReservation(id, access.isStaff());
    }

    /** Califica una estancia terminada del cliente autenticado. Cada estancia admite una sola calificación. */
    @PostMapping("/{id}/rating")
    @Operation(summary = "Calificar una estancia", description = "Guarda de 1 a 5 estrellas y un comentario opcional para una reserva con check-out.")
    public RatingDTO rateReservation(
        @PathVariable Integer id,
        @RequestParam Integer clientId,
        @Valid @RequestBody RatingRequestDTO rating
    ) {
        access.requireOwnReservation(id, clientId);
        return ratingService.rate(
            id,
            clientId,
            rating.toRating()
        );
    }

    /** Check-in del tablero del operario: también marca la habitación como ocupada. */
    @PutMapping("/{id}/check-in")
    public void checkIn(@PathVariable Integer id) {
        reservationService.checkIn(id);
    }

    /** Check-out con saldo cero: la habitación pasa a limpieza. */
    @PutMapping("/{id}/check-out")
    public void checkOut(@PathVariable Integer id) {
        reservationService.checkOut(id);
    }

    @DeleteMapping("/{id}")
    public void deleteReservation(@PathVariable Integer id) {
        reservationService.deleteReservation(id);
    }

    @GetMapping("/{id}/details")
    public ReservationDetailDTO readReservationDetails(@PathVariable Integer id) {
        access.requireReservationOrStaff(id);
        return reservationService.readReservationDetails(id);
    }

    /** Comprueba la propiedad antes de generar el comprobante con los movimientos de la reserva. */
    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> downloadReservationPdf(@PathVariable Integer id) {
        access.requireReservationOrStaff(id);
        ReservationDetailDTO detail = reservationService.readReservationDetails(id);
        byte[] pdf = pdfService.createDetailed(detail);
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_PDF)
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"reserva-" + id + ".pdf\""
            )
            .body(pdf);
    }

    @GetMapping("/history")
    public List<ReservationDetailDTO> listClientReservationHistory(@RequestParam Integer clientId) {
        access.requireClientOrStaff(clientId);
        return reservationService.listClientHistory(clientId);
    }
}
