package com.example.demo.service;

import com.example.demo.dto.request.RoomHoldRequestDTO;
import com.example.demo.dto.response.BookingQuoteDTO;
import com.example.demo.dto.response.RoomHoldDTO;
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
import com.example.demo.entities.RoomHold;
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
import com.example.demo.repository.RoomHoldRepository;
import com.example.demo.repository.RoomTypeRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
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
import org.springframework.scheduling.annotation.Scheduled;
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
    private static final Duration HOLD_DURATION = Duration.ofMinutes(15);
    private final RoomHoldRepository holds;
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
    // Los avisos dentro de la web se guardan en la misma transacción que la reserva.
    private final ReservationNotificationService notifications;

    public BookingService(
        TimeService timeService,
        SubscriptionRepository subscriptions,
        RoomRepository roomRepository,
        RoomTypeRepository roomTypeRepository,
        ClientRepository clientRepository,
        ReservationRules reservationRules,
        ReservationRepository reservationRepository,
        ReservationBillingService billingService,
        BookingPaymentValidator paymentValidator,
        ReservationMailService reservationMail,
        RoomHoldRepository holds,
        ReservationNotificationService notifications
    ) {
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
        this.holds = holds;
        this.notifications = notifications;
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
        Integer guests,
        Integer clientId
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
        occupiedRooms.addAll(holds.findHeldRoomIds(
            checkIn,
            checkOut,
            Instant.now(),
            clientId
        ));
        Integer heldRoomId = clientId == null ? null : holds.findByClientId(clientId)
            .filter(hold -> hold.getExpiresAt().isAfter(Instant.now()))
            .filter(hold -> hold.matches(hold.getRoomId(), checkIn, checkOut))
            .map(RoomHold::getRoomId)
            .orElse(null);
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
                room.getRoomId().equals(heldRoomId),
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
        Client client = lockClient(clientId(input));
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
            automaticAssignment,
            client.getClientId()
        );
        Payment initial = input.getInitialPayment();
        if (initial != null) {
            paymentValidator.validate(
                initial,
                quote.total()
            );
        }
        ReservationDetailDTO detail = saveBooking(
            client,
            room,
            quote,
            reservationRules.selectedServices(serviceIds),
            initial,
            null,
            null
        );
        releaseMatchingHold(
            client.getClientId(),
            room.getRoomId(),
            quote
        );
        return detail;
    }

    /** Crea o reutiliza la retención bajo los mismos bloqueos que una reserva definitiva. */
    public RoomHoldDTO holdRoom(RoomHoldRequestDTO request) {
        Client client = lockClient(request.client().clientId());
        Reservation input = holdInput(request);
        reservationRules.checkNewStay(
            input.getCheckInDate(),
            input.getCheckOutDate(),
            input.getGuestCount()
        );
        Integer typeId = reservationRules.roomTypeId(input);
        lockRoomType(typeId);
        RoomHold previous = holds
            .findByClientId(client.getClientId())
            .orElse(null);
        Instant now = Instant.now();
        Room room = selectAvailableRoom(
            input,
            typeId,
            true,
            client.getClientId()
        );
        if (previous != null && previous.getExpiresAt().isAfter(now)
                && previous.matches(room.getRoomId(), input.getCheckInDate(), input.getCheckOutDate())) {
            return new RoomHoldDTO(
                room.getRoomId(),
                room.getFloor(),
                previous.getExpiresAt()
            );
        }
        if (previous != null) {
            holds.deleteHold(previous.getId());
        }
        RoomHold hold = holds.save(RoomHold
            .builder()
            .roomId(room.getRoomId())
            .clientId(client.getClientId())
            .checkIn(input.getCheckInDate())
            .checkOut(input.getCheckOutDate())
            .expiresAt(now.plus(HOLD_DURATION))
            .build());
        return new RoomHoldDTO(
            room.getRoomId(),
            room.getFloor(),
            hold.getExpiresAt()
        );
    }

    /** Devuelve una selección válida. El vencimiento original también se aplica al enlace de Wompi. */
    public RoomHold requireHold(RoomHoldRequestDTO request) {
        Client client = lockClient(request.client().clientId());
        Integer roomId = request.room().roomId();
        RoomHold hold = holds.findByClientId(client.getClientId()).orElse(null);
        if (hold == null || !hold.getExpiresAt().isAfter(Instant.now())
                || !hold.matches(roomId, request.checkInDate(), request.checkOutDate())) {
            throw new FieldException(
                HttpStatus.CONFLICT,
                "roomId",
                "Your room hold has expired. Please select a room again."
            );
        }
        Room room = roomRepository.findById(roomId).orElseThrow();
        if (!room.getRoomType().getRoomTypeId().equals(reservationRules.roomTypeId(holdInput(request)))) {
            throw conflictForRoom();
        }
        return hold;
    }

    /** Aplica una cotización aprobada con el precio firmado. Una habitación ocupada requiere reembolso. */
    public Integer confirmPaidBooking(
        Integer clientId,
        Integer roomId,
        BookingQuoteDTO quote,
        BigDecimal amount,
        String transactionId
    ) {
        Client client = clientRepository.lockForSubscription(clientId).orElse(null);
        Room selected = roomRepository.findById(roomId).orElse(null);
        if (client == null || selected == null || quote.checkInDate().isBefore(timeService.getCurrentDate())) {
            return null;
        }
        lockRoomType(selected.getRoomType().getRoomTypeId());
        List<Room> candidates = roomRepository.findAvailableForBooking(
            quote.checkInDate(),
            quote.checkOutDate(),
            quote.guestCount(),
            null,
            clientId,
            Instant.now()
        );
        Room room = candidates
            .stream()
            .filter(candidate -> candidate.getRoomId().equals(roomId))
            .findFirst()
            .orElse(null);
        if (room == null) {
            return null;
        }
        // Los servicios se mantienen por referencia. El folio toma nombre y precio de la cotización original.
        List<Integer> serviceIds = quote
            .services()
            .stream()
            .map(QuoteServiceDTO::serviceId)
            .toList();
        List<Service> services = reservationRules.resolveServices(
            serviceIds,
            Set.copyOf(serviceIds)
        );
        ReservationDetailDTO detail = saveBooking(
            client,
            room,
            quote,
            services,
            null,
            amount,
            transactionId
        );
        releaseMatchingHold(
            clientId,
            roomId,
            quote
        );
        return detail.reservation().getReservationId();
    }

    // La disponibilidad ya excluye retenciones vencidas. La tarea solo elimina esas filas.
    @Scheduled(fixedDelay = 120000)
    public void deleteExpiredRoomHolds() {
        holds.deleteExpiredHolds(Instant.now());
    }

    private Reservation holdInput(RoomHoldRequestDTO request) {
        Reservation input = new Reservation();
        input.setCheckInDate(request.checkInDate());
        input.setCheckOutDate(request.checkOutDate());
        input.setGuestCount(request.guestCount());
        input.setRoom(request.room().toRoom());
        return input;
    }

    private Client lockClient(Integer clientId) {
        return clientRepository
            .lockForSubscription(clientId)
            .orElseThrow(() -> problem("Client not found. Please sign in again."));
    }

    private void lockRoomType(Integer typeId) {
        roomTypeRepository
            .lockForBooking(typeId)
            .orElseThrow(() -> invalid("roomType", "The selected room type does not exist."));
    }

    private FieldException conflictForRoom() {
        return new FieldException(
            HttpStatus.CONFLICT,
            "roomId",
            "The selected room is no longer available for these dates. Please choose another room."
        );
    }

    private void releaseMatchingHold(
        Integer clientId,
        Integer roomId,
        BookingQuoteDTO quote
    ) {
        holds.releaseMatchingHold(
            clientId,
            roomId,
            quote.checkInDate(),
            quote.checkOutDate()
        );
    }

    private ReservationDetailDTO saveBooking(
        Client client,
        Room room,
        BookingQuoteDTO quote,
        List<Service> services,
        Payment initial,
        BigDecimal wompiAmount,
        String transactionId
    ) {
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
                .checkInDate(quote.checkInDate())
                .checkOutDate(quote.checkOutDate())
                .guestCount(quote.guestCount())
                .nightlyPrice(quote
                    .roomType()
                    .nightlyPrice())
                .discountApplied(quote.discountApplied())
                .total(quote.total())
                .createdAt(now)
                .status(ReservationStatus.PENDING)
                .client(client)
                .room(room)
                .services(services)
                // Todos los huéspedes toman el país de quien reserva (ZZ si no lo informó). Queda guardado en la reserva.
                .guestOrigins(GuestOrigins.allFrom(
                    client.getCountryCode(),
                    quote.guestCount()
                ))
                .build());
        if (wompiAmount == null) {
            billingService.createFolio(
                reservation,
                initial,
                quote.total()
            );
        } else {
            billingService.createPaidWompiFolio(
                reservation,
                quote,
                wompiAmount,
                transactionId
            );
        }
        ReservationDetailDTO detail = billingService.detail(reservation);
        reservationMail.enqueue(
            client.getEmail(),
            detail
        );
        notifications.reservationCreated(
            reservation,
            detail
        );
        return detail;
    }

    /** Respeta la unidad elegida o sortea una de las unidades del tipo después de adquirir el bloqueo. */
    private Room selectAvailableRoom(
        Reservation input,
        Integer typeId,
        boolean automaticAssignment,
        Integer clientId
    ) {
        Integer requestedRoomId = input.getRoom().getRoomId();
        List<Room> availableRooms = roomRepository.findAvailableForBooking(
            input.getCheckInDate(),
            input.getCheckOutDate(),
            input.getGuestCount(),
            null,
            clientId,
            Instant.now()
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
            throw conflictForRoom();
        }
        if (!candidates.isEmpty()) {
            // El índice pseudoelegido tiene la misma probabilidad para cada habitación disponible del tipo.
            int index = ThreadLocalRandom.current().nextInt(candidates.size());
            return candidates.get(index);
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT,
                "The selected room type is no longer available for these dates and guests. Please choose another room type, change the dates or reduce the number of guests.");
    }

    /** Obtiene el identificador que permite bloquear el cliente persistido. */
    private Integer clientId(Reservation input) {
        Integer id = input.getClient() == null ? null : input
            .getClient()
            .getClientId();
        if (id == null) {
            throw problem("Sign in to make a reservation.");
        }
        return id;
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
