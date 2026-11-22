package com.example.demo.service;

import com.example.demo.dto.response.BookingQuoteDTO;
import com.example.demo.dto.response.BookingFloorRoomDTO;
import com.example.demo.dto.response.BookingFloorRoomDTO.Availability;
import com.example.demo.dto.response.QuoteRoomTypeDTO;
import com.example.demo.dto.response.QuoteServiceDTO;
import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.dto.response.RoomTypeAvailabilityDTO;
import com.example.demo.dto.response.RoomTypeListDTO;
import com.example.demo.dto.response.ServiceCatalogDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.Service;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.exception.FieldException;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.repository.SubscriptionRepository;
import com.example.demo.repository.RoomRepository;
import com.example.demo.repository.RoomTypeRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Prepara y crea reservas nuevas: disponibilidad, cotización y asignación
 * de habitación dentro de la transacción de creación.
 */
@Component
// La transacción confirma todos los cambios juntos o los revierte si falla una etapa.
@Transactional
public class BookingService {
    private final TimeService timeService;
    private final SubscriptionRepository subscriptions;
    private final RoomRepository roomRepository;
    private final RoomTypeRepository roomTypeRepository;
    private final ClientRepository clientRepository;
    private final ReservationRules reservationRules;
    private final ReservationRepository reservationRepository;
    private final ReservationBillingService billingService;
    private final BookingPaymentValidator paymentValidator;
    // El correo se encola al confirmar la reserva; SMTP no bloquea ni revierte su creación.
    private final ReservationMailService reservationMail;

    public BookingService(TimeService timeService, SubscriptionRepository subscriptions, RoomRepository roomRepository, RoomTypeRepository roomTypeRepository,
            ClientRepository clientRepository, ReservationRules reservationRules,
            ReservationRepository reservationRepository, ReservationBillingService billingService,
            BookingPaymentValidator paymentValidator, ReservationMailService reservationMail) {
        this.timeService = timeService;
        this.subscriptions = subscriptions;
        this.roomRepository = roomRepository;
        this.roomTypeRepository = roomTypeRepository;
        this.clientRepository = clientRepository;
        this.reservationRules = reservationRules;
        this.reservationRepository = reservationRepository;
        this.billingService = billingService;
        this.paymentValidator = paymentValidator;
        this.reservationMail = reservationMail;
    }

    /**
     * Valida la estancia y cuenta las habitaciones disponibles por tipo para todas
     * las noches y huéspedes de la búsqueda. Explica si no hay opciones.
     */
    public List<RoomTypeAvailabilityDTO> listAvailableRoomTypes(
        LocalDate checkIn,
        LocalDate checkOut,
        Integer guests
    ) {
        reservationRules.checkNewStay(
            checkIn,
            checkOut,
            guests
        );
        Map<Integer, RoomTypeAvailabilityDTO> result = new LinkedHashMap<>();
        for (Room room : roomRepository.findAvailableForBooking(
            checkIn,
            checkOut,
            guests,
            null
        )) {
            RoomType type = room.getRoomType();
            RoomTypeAvailabilityDTO current = result.get(type.getRoomTypeId());
            // La misma consulta determina las opciones y su conteo. No cuenta habitaciones ocupadas en parte de la estancia.
            if (current == null) {
                result.put(
                    type.getRoomTypeId(),
                    new RoomTypeAvailabilityDTO(
                        RoomTypeListDTO.fromRoomType(type),
                        1
                    )
                );
            } else {
                result.put(
                    type.getRoomTypeId(),
                    new RoomTypeAvailabilityDTO(
                        current.roomType(),
                        current.availableRooms() + 1
                    )
                );
            }
        }
        if (result.isEmpty()) {
            Integer maximum = roomRepository.findMaximumBookableCapacity();
            if (maximum == null) {
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No rooms are currently enabled for booking. Please contact the hotel."
                );
            }
            if (guests > maximum) {
                throw invalid(
                    "guestCount",
                    "No bookable room can accommodate " + guests + " guests. The maximum is "
                        + maximum + ". Please reduce the number of guests."
                );
            }
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "No rooms are available for the selected dates and guest count. Please change the dates or the number of guests."
            );
        }
        return new ArrayList<>(result.values());
    }

    /** Devuelve el inventario del plano. La selección se vuelve a validar al confirmar. */
    @Transactional(readOnly = true)
    public List<BookingFloorRoomDTO> listFloorRooms(
        LocalDate checkIn,
        LocalDate checkOut,
        Integer guests
    ) {
        reservationRules.checkNewStay(
            checkIn,
            checkOut,
            guests
        );
        Set<Integer> occupiedRooms = new HashSet<>(reservationRepository.findOccupiedRoomIds(
            checkIn,
            checkOut
        ));
        List<BookingFloorRoomDTO> result = new ArrayList<>();
        for (Room room : roomRepository.findRoomsOnBookableFloors()) {
            RoomType type = room.getRoomType();
            result.add(new BookingFloorRoomDTO(
                room.getRoomId(),
                room.getNumber(),
                room.getFloor(),
                type.getRoomTypeId(),
                type.getName(),
                type.getNightlyPrice(),
                type.getMaxCapacity(),
                type.getAreaSquareMeters(),
                type.getSingleBeds(),
                type.getDoubleBeds(),
                type.getBathrooms(),
                type.getTvInches(),
                availability(
                    room,
                    guests,
                    occupiedRooms
                )
            ));
        }
        return result;
    }

    private Availability availability(
        Room room,
        int guests,
        Set<Integer> occupiedRooms
    ) {
        if (occupiedRooms.contains(room.getRoomId())) {
            return Availability.OCCUPIED;
        }
        if (room.getActivationStatus() == ActivationStatus.INACTIVE) {
            return Availability.INACTIVE;
        }
        if (room.getStatus() == RoomStatus.MAINTENANCE) {
            return Availability.MAINTENANCE;
        }
        if (room.getRoomType().getMaxCapacity() < guests) {
            return Availability.INSUFFICIENT_CAPACITY;
        }
        return Availability.AVAILABLE;
    }

    /**
     * Valida fechas, capacidad y servicios. Calcula noches, alojamiento y total sin
     * guardar nada.
     */
    public BookingQuoteDTO quoteReservation(
        Integer roomTypeId,
        LocalDate checkIn,
        LocalDate checkOut,
        Integer guests,
        List<Integer> serviceIds,
        Integer clientId
    ) {
        reservationRules.checkNewStay(
            checkIn,
            checkOut,
            guests
        );
        RoomType type = roomTypeRepository
            .findById(roomTypeId)
                .orElseThrow(() -> invalid(
                    "roomType",
                    "The selected room type does not exist."
                ));
        reservationRules.checkCapacity(
            type,
            guests
        );
        List<Service> selected = reservationRules.selectedServices(serviceIds);
        long nights = ChronoUnit
            .DAYS
            .between(
            checkIn,
            checkOut
        );
        BigDecimal stayTotal = type
            .getNightlyPrice()
            .multiply(BigDecimal.valueOf(nights));
        BigDecimal servicesTotal = BigDecimal.ZERO;
        List<QuoteServiceDTO> serviceOptions = new ArrayList<>();
        for (Service service : selected) {
            servicesTotal = servicesTotal.add(service.getPrice());
            serviceOptions.add(QuoteServiceDTO.fromService(service));
        }
        BigDecimal subtotal = stayTotal.add(servicesTotal);
        // La existencia del plan concede el beneficio incluso en DELAYED. La cotización no lo guarda en reservas anteriores.
        boolean discountApplied = clientId != null && subscriptions.existsByClient_ClientId(clientId);
        return new BookingQuoteDTO(
            QuoteRoomTypeDTO.fromRoomType(type),
            checkIn,
            checkOut,
            guests,
            nights,
            stayTotal,
            serviceOptions,
            subtotal,
            Reservation.discountedTotal(
                subtotal,
                discountApplied
            ),
            discountApplied
        );
    }

    /** Conserva la asignación histórica para las llamadas que solo indican un tipo. */
    public ReservationDetailDTO createReservation(Reservation input) {
        return createReservation(
            input,
            false
        );
    }

    /**
     * Resuelve el cliente, bloquea el tipo, cotiza, asigna habitación y guarda
     * reserva y folio.
     */
    public ReservationDetailDTO createReservation(
        Reservation input,
        boolean automaticAssignment
    ) {
        Integer typeId = reservationRules.roomTypeId(input);
        Client client = client(input);
        // El bloqueo se mantiene hasta terminar la transacción. Después se consulta la
        // disponibilidad real.
        roomTypeRepository
            .lockForBooking(typeId)
                .orElseThrow(() -> invalid(
                    "roomType",
                    "The selected room type does not exist."
                ));
        List<Integer> serviceIds = reservationRules.serviceIds(input);
        BookingQuoteDTO quote = quoteReservation(
            typeId,
            input.getCheckInDate(),
            input.getCheckOutDate(),
            input.getGuestCount(),
            serviceIds,
            client.getClientId()
        );
        Room room = selectAvailableRoom(
            input,
            typeId,
            automaticAssignment
        );
        Payment initial = input.getInitialPayment();
        if (initial != null) {
            paymentValidator.validate(
                initial,
                quote.total()
            );
        }
        LocalDateTime now = timeService.getCurrentDateTime();
        // UUID genera un valor aleatorio del que se toman ocho caracteres para el código visible, no para el ID de la BD.
        Reservation reservation = reservationRepository.save(Reservation
            .builder()
                .reservationCode("ATL-" + UUID
                    .randomUUID()
                    .toString()
                    .substring(
                    0,
                    8
                )
                    .toUpperCase())
                .checkInDate(input.getCheckInDate())
                .checkOutDate(input.getCheckOutDate())
                .guestCount(input.getGuestCount())
                .nightlyPrice(quote
                    .roomType()
                    .nightlyPrice())
                .discountApplied(quote.discountApplied())
                .total(quote.total())
                .createdAt(now)
                .status(ReservationStatus.PENDING)
                .client(client)
                .room(room)
                .services(reservationRules.selectedServices(serviceIds))
                .build());
        billingService.createFolio(
            reservation,
            initial,
            quote.total()
        );
        ReservationDetailDTO detail = billingService.detail(reservation);
        reservationMail.enqueue(
            client.getEmail(),
            detail
        );
        return detail;
    }

    /** Respeta la unidad elegida o sortea una de las unidades del tipo después de adquirir el bloqueo. */
    private Room selectAvailableRoom(
        Reservation input,
        Integer typeId,
        boolean automaticAssignment
    ) {
        Integer requestedRoomId = input.getRoom().getRoomId();
        List<Room> availableRooms = roomRepository.findAvailableForBooking(
            input.getCheckInDate(),
            input.getCheckOutDate(),
            input.getGuestCount(),
            null
        );
        List<Room> candidates = new ArrayList<>();
        for (Room room : availableRooms) {
            if (!room.getRoomType().getRoomTypeId().equals(typeId)) {
                continue;
            }
            if (requestedRoomId == null && !automaticAssignment) {
                return room;
            }
            if (requestedRoomId != null && requestedRoomId.equals(room.getRoomId())) {
                return room;
            }
            candidates.add(room);
        }
        if (requestedRoomId != null) {
            throw new FieldException(
                HttpStatus.CONFLICT,
                "roomId",
                "The selected room is no longer available for these dates. Please choose another room."
            );
        }
        if (!candidates.isEmpty()) {
            // El índice pseudoelegido tiene la misma probabilidad para cada habitación disponible del tipo.
            int index = ThreadLocalRandom.current().nextInt(candidates.size());
            return candidates.get(index);
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT,
                "The selected room type is no longer available for these dates and guests. Please choose another room type, change the dates or reduce the number of guests.");
    }

    /** Resuelve el cliente persistido a partir del identificador recibido. */
    private Client client(Reservation input) {
        Integer id = input.getClient() == null ? null : input
            .getClient()
            .getClientId();
        if (id == null) {
            throw problem("Sign in to make a reservation.");
        }
        return clientRepository
            .findById(id)
            .orElseThrow(() -> problem("Client not found. Please sign in again."));
    }

    /** Mantiene la respuesta general de error del contrato existente. */
    private ResponseStatusException problem(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    /** Asocia la regla incumplida con el campo que debe corregir Angular. */
    private FieldException invalid(String field, String message) {
        return new FieldException(HttpStatus.BAD_REQUEST, field, message);
    }

}
