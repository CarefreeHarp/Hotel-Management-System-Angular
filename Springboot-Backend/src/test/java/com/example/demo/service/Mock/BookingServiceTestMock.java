package com.example.demo.service.Mock;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

import com.example.demo.dto.response.ReservationDTO;
import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.SubscriptionRepository;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.repository.RoomRepository;
import com.example.demo.repository.RoomHoldRepository;
import com.example.demo.repository.RoomTypeRepository;
import com.example.demo.service.BookingPaymentValidator;
import com.example.demo.service.BookingService;
import com.example.demo.service.ReservationBillingService;
import com.example.demo.service.ReservationMailService;
import com.example.demo.service.ReservationNotificationService;
import com.example.demo.service.ReservationRules;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import com.example.demo.service.TimeService;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Prueba los tres escenarios de creación con BookingService real y colaboradores simulados.
 * No carga Spring ni ejecuta SQL. La disponibilidad y el detalle del folio son respuestas simuladas.
 * Comprueba la habitación asignada en la entidad enviada a guardar y los resultados o errores.
 * Los cruces reales y la persistencia del folio se comprueban en la suite de integración.
 * MockitoExtension administra los mocks. No necesita limpieza con AfterEach ni verificaciones de llamadas.
 */
@ExtendWith(MockitoExtension.class)
public class BookingServiceTestMock {
    // Evita generar o encolar correos en estas pruebas unitarias de asignación de habitaciones.
    @Mock
    private ReservationMailService reservationMail;

    // Las reglas de las notificaciones tienen su propia prueba. Aquí solo se evita guardarlas.
    @Mock
    private ReservationNotificationService notifications;

    private static final Integer CLIENT_ID = 10;
    private static final Integer ROOM_TYPE_ID = 20;
    private static final BigDecimal NIGHTLY_PRICE = new BigDecimal("250000.00");
    private static final BigDecimal STAY_TOTAL = new BigDecimal("500000.00");

    // Mock crea colaboradores simulados. Sin configurar esta consulta booleana, Mockito responde false y no aplica el plan.
    @Mock
    private SubscriptionRepository subscriptions;

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private RoomHoldRepository roomHolds;

    @Mock
    private RoomTypeRepository roomTypeRepository;

    @Mock
    private ClientRepository clientRepository;

    @Mock
    private ReservationRules reservationRules;

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private ReservationBillingService billingService;

    @Mock
    private BookingPaymentValidator paymentValidator;

    // Spy usa los métodos reales de este reloj salvo los que la prueba configure explícitamente.
    // El publicador vacío no programa avances. Esta prueba unitaria no arranca el coordinador de Spring.
    @Spy
    private TimeService timeService = new TimeService(event -> { });

    // InjectMocks construye el servicio real con los colaboradores anteriores, sin arrancar Spring.
    @InjectMocks
    private BookingService bookingService;

    private Client client;
    private RoomType roomType;
    private Room firstRoom;
    private Room secondRoom;
    private Reservation input;
    private LocalDate checkIn;
    private LocalDate checkOut;
    private List<Reservation> savedReservations;

    @BeforeEach
    public void setUp() {
        // Los ids y las respuestas son simulados. No se abre una base de datos.
        checkIn = LocalDate
            .now()
            .plusDays(10);
        checkOut = checkIn.plusDays(2);
        savedReservations = new ArrayList<>();
        client = Client
            .builder()
                .clientId(CLIENT_ID)
                .name("Ana")
                .lastName("Gómez")
                .build();
        roomType = RoomType
            .builder()
                .roomTypeId(ROOM_TYPE_ID)
                .name("Standard booking")
                .description("Standard room for booking tests")
                .nightlyPrice(NIGHTLY_PRICE)
                .maxCapacity(2)
                .mainPhoto("https://example.com/room.jpg")
                .build();
        firstRoom = newRoom(101);
        secondRoom = newRoom(102);
        input = Reservation
            .builder()
                .client(client)
                .room(Room
                    .builder()
                        .roomType(roomType)
                        .build())
                .checkInDate(checkIn)
                .checkOutDate(checkOut)
                .guestCount(2)
                .build();

        // La cotización usa el código real del servicio y datos válidos de sus colaboradores.
        when(reservationRules.roomTypeId(input)).thenReturn(ROOM_TYPE_ID);
        when(clientRepository.lockForSubscription(CLIENT_ID)).thenReturn(Optional.of(client));
        when(roomTypeRepository.lockForBooking(ROOM_TYPE_ID)).thenReturn(Optional.of(roomType));
        when(roomTypeRepository.findById(ROOM_TYPE_ID)).thenReturn(Optional.of(roomType));
        when(reservationRules.serviceIds(input)).thenReturn(List.of());
        when(reservationRules.selectedServices(List.of())).thenReturn(List.of());
    }

    // ---------- Crear reserva ----------

    @Test
    public void BookingService_createReservation_AvailableRoomCreatesReservationAndFolio() {
        // arrange
        // El mock devuelve dos habitaciones libres, en el mismo orden que la consulta real.
        when(roomRepository.findAvailableForBooking(
            eq(checkIn),
            eq(checkOut),
            eq(2),
            isNull(),
            eq(CLIENT_ID),
            any(Instant.class)
        ))
                .thenReturn(List.of(firstRoom, secondRoom));
        prepareSuccessfulCreation();

        // act
        ReservationDetailDTO result = bookingService.createReservation(input);

        // assert
        // Se comprueba la entidad enviada a guardar. El folio devuelto es simulado, no persistido.
        Assertions
            .assertThat(savedReservations)
            .hasSize(1);
        Reservation saved = savedReservations.get(0);
        Assertions
            .assertThat(saved
            .getRoom()
            .getRoomId())
            .isEqualTo(firstRoom.getRoomId());
        Assertions
            .assertThat(saved
            .getClient()
            .getClientId())
            .isEqualTo(CLIENT_ID);
        Assertions
            .assertThat(saved.getCheckInDate())
            .isEqualTo(checkIn);
        Assertions
            .assertThat(saved.getCheckOutDate())
            .isEqualTo(checkOut);
        Assertions
            .assertThat(saved.getGuestCount())
            .isEqualTo(2);
        Assertions
            .assertThat(saved.getStatus())
            .isEqualTo(ReservationStatus.PENDING);
        Assertions
            .assertThat(saved.getNightlyPrice())
            .isEqualByComparingTo(NIGHTLY_PRICE);
        Assertions
            .assertThat(saved.getReservationCode())
            .startsWith("ATL-");
        Assertions
            .assertThat(saved.getCreatedAt())
            .isNotNull();
        Assertions
            .assertThat(result
            .reservation()
            .getReservationId())
            .isEqualTo(saved.getReservationId());
        Assertions
            .assertThat(result
            .reservation()
            .getRoomNumber())
            .isEqualTo(101);
        Assertions
            .assertThat(result.folioId())
            .isEqualTo(200);
        Assertions
            .assertThat(result.folioStatus())
            .isEqualTo("PENDING");
        Assertions
            .assertThat(result.total())
            .isEqualByComparingTo(STAY_TOTAL);
        Assertions
            .assertThat(result.balance())
            .isEqualByComparingTo(STAY_TOTAL);
    }

    @Test
    public void BookingService_createReservation_OverlappingReservationUsesAnotherRoom() {
        // arrange
        // Simula que el repositorio excluyó la habitación 101 por un cruce y dejó disponible la 102.
        when(roomRepository.findAvailableForBooking(
            eq(checkIn),
            eq(checkOut),
            eq(2),
            isNull(),
            eq(CLIENT_ID),
            any(Instant.class)
        ))
                .thenReturn(List.of(secondRoom));
        prepareSuccessfulCreation();

        // act
        ReservationDetailDTO result = bookingService.createReservation(input);

        // assert
        // La selección real de BookingService debe utilizar la única alternativa recibida.
        Assertions
            .assertThat(savedReservations)
            .hasSize(1);
        Reservation saved = savedReservations.get(0);
        Assertions
            .assertThat(saved
            .getRoom()
            .getRoomId())
            .isEqualTo(secondRoom.getRoomId());
        Assertions
            .assertThat(saved
            .getRoom()
            .getRoomId())
            .isNotEqualTo(firstRoom.getRoomId());
        Assertions
            .assertThat(saved.getStatus())
            .isEqualTo(ReservationStatus.PENDING);
        Assertions
            .assertThat(result
            .reservation()
            .getRoomNumber())
            .isEqualTo(102);
        Assertions
            .assertThat(result.total())
            .isEqualByComparingTo(STAY_TOTAL);
    }

    @Test
    public void BookingService_createReservation_NoAvailableRoomsThrowsConflict() {
        // arrange
        // La lista vacía representa el resultado de no tener habitaciones disponibles para la estancia.
        when(roomRepository.findAvailableForBooking(
            eq(checkIn),
            eq(checkOut),
            eq(2),
            isNull(),
            eq(CLIENT_ID),
            any(Instant.class)
        ))
                .thenReturn(List.of());

        // act
        Throwable thrown = Assertions.catchThrowable(() -> bookingService.createReservation(input));

        // assert
        // Se comprueba la excepción del servicio. La ausencia de escrituras reales se prueba en integración.
        Assertions
            .assertThat(thrown)
            .isInstanceOfSatisfying(ResponseStatusException.class, error -> {
            Assertions
                .assertThat(error.getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
            Assertions
                .assertThat(error.getReason())
                .isEqualTo(
                    "The selected room type is no longer available for these dates and guests. Please choose another room type, change the dates or reduce the number of guests.");
        });
    }

    // ---------- Utilidades ----------

    private Room newRoom(Integer number) {
        return Room
            .builder()
                .roomId(number)
                .number(number)
                .floor(1)
                .status(RoomStatus.AVAILABLE)
                .roomType(roomType)
                .build();
    }

    /**
     * Simula la asignación del id y conserva la entidad recibida para comprobar sus datos con asserts.
     * El detalle financiero es una respuesta simulada del colaborador, no un folio generado en H2.
     */
    private void prepareSuccessfulCreation() {
        // any acepta cualquier Reservation y thenAnswer calcula la respuesta usando el argumento real de esa llamada.
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(invocation -> {
            Reservation saved = invocation.getArgument(
                0,
                Reservation.class
            );
            saved.setReservationId(100);
            savedReservations.add(saved);
            return saved;
        });
        when(billingService.detail(any(Reservation.class))).thenAnswer(invocation -> {
            Reservation saved = invocation.getArgument(
                0,
                Reservation.class
            );
            return new ReservationDetailDTO(
                ReservationDTO.fromReservation(saved),
                CLIENT_ID,
                1,
                2,
                saved.getCreatedAt(),
                NIGHTLY_PRICE,
                2L,
                200,
                "PENDING",
                saved.getCreatedAt(),
                STAY_TOTAL,
                STAY_TOTAL,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                STAY_TOTAL,
                List.of(),
                List.of(),
                List.of(),
                roomType.getMainPhoto(),
                false,
                null
            );
        });
    }
}
