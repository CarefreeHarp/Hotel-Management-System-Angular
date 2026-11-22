package com.example.demo.service.Mock;

import static org.mockito.Mockito.when;

import com.example.demo.dto.response.ReservationDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.repository.OperatorRepository;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.repository.RoomRepository;
import com.example.demo.repository.RoomTypeRepository;
import com.example.demo.service.ReservationBillingService;
import com.example.demo.service.ReservationNotificationService;
import com.example.demo.service.ReservationRules;
import com.example.demo.service.ReservationServiceImpl;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
 * Prueba los mismos doce escenarios básicos que la suite de integración, con el servicio real
 * y sus colaboradores simulados. No carga Spring ni ejecuta SQL. Las consultas y actualizaciones
 * del repositorio se simulan, por lo que estas pruebas verifican resultados y errores,
 * no el filtrado SQL ni la persistencia. Mockito reinicia los mocks entre pruebas.
 */
@ExtendWith(MockitoExtension.class)
public class ReservationServiceTestMock {

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private RoomTypeRepository roomTypeRepository;

    @Mock
    private ReservationRules reservationRules;

    @Mock
    private ReservationBillingService billingService;

    @Mock
    private OperatorRepository operatorRepository;

    // Las reglas de las notificaciones tienen su propia prueba. Aquí solo se evita guardarlas.
    @Mock
    private ReservationNotificationService notifications;

    // Spy conserva el comportamiento real del reloj. Los repositorios y las reglas marcados Mock siguen siendo simulados.
    // El publicador vacío mantiene el reloj independiente del planificador de Spring en esta prueba unitaria.
    @Spy
    private TimeService timeService = new TimeService(event -> { });

    // InjectMocks inyecta esos colaboradores en el servicio real sin crear un contexto de Spring ni abrir H2.
    @InjectMocks
    private ReservationServiceImpl reservationService;

    private static final Integer ANA_ID = 10;
    private static final Integer CLIENT_WITHOUT_RESERVATIONS_ID = 30;
    private static final Integer ROOM_ID = 101;
    private static final Integer ROOM_WITHOUT_RESERVATIONS_ID = 103;
    private static final Integer BREAKFAST_ID = 201;
    private static final Integer SERVICE_WITHOUT_RESERVATIONS_ID = 203;
    private Reservation firstReservation;
    private ReservationDTO firstSummary;
    private ReservationDTO laterSummary;
    private ReservationDTO otherClientSummary;

    @BeforeEach
    public void setUp() {
        // Aquí los ids son datos simulados, no valores generados por una base de datos.
        // Los DTO representan el resultado del repositorio, sin reutilizar el mapeo que probamos.
        firstSummary = newSummary(1, "TEST-001", ANA_ID, "Ana Gómez", 101, LocalDate.of(2026, 6, 10));
        laterSummary = newSummary(2, "TEST-002", ANA_ID, "Ana Gómez", 101, LocalDate.of(2026, 6, 20));
        otherClientSummary = newSummary(3, "TEST-003", 20, "Luis Pérez", 102, LocalDate.of(2026, 6, 15));
        Client ana = Client
            .builder()
                .clientId(ANA_ID)
                .name("Ana")
                .lastName("Gómez")
                .build();
        RoomType roomType = RoomType
            .builder()
                .roomTypeId(50)
                .name("Standard")
                .mainPhoto("https://example.com/room.jpg")
                .build();
        Room room = Room
            .builder()
                .roomId(ROOM_ID)
                .number(101)
                .roomType(roomType)
                .build();
        firstReservation = Reservation
            .builder()
                .reservationId(1)
                .reservationCode("TEST-001")
                .client(ana)
                .room(room)
                .checkInDate(LocalDate.of(2026, 6, 10))
                .checkOutDate(LocalDate.of(2026, 6, 12))
                .guestCount(2)
                .status(ReservationStatus.CONFIRMED)
                .createdAt(LocalDateTime.of(2026, 5, 1, 10, 0))
                .build();
    }

    // ---------- Listar reservas ----------

    @Test
    public void ReservationService_listReservations_ReturnsAllReservations() {
        // arrange
        // El repositorio simulado ya entrega el resultado en orden descendente de llegada.
        List<ReservationDTO> expected = List.of(laterSummary, otherClientSummary, firstSummary);
        when(reservationRepository.findAllForList()).thenReturn(expected);

        // act
        List<ReservationDTO> reservations = reservationService.listReservations();

        // assert
        // El servicio conserva los datos y el orden. El SQL se verifica en integración.
        Assertions
            .assertThat(reservations)
            .containsExactlyElementsOf(expected);
    }

    @Test
    public void ReservationService_listReservations_NoReservationsReturnsEmpty() {
        // arrange
        when(reservationRepository.findAllForList()).thenReturn(List.of());

        // act
        List<ReservationDTO> reservations = reservationService.listReservations();

        // assert
        // El resultado vacío es válido y no debe transformarse en una excepción.
        Assertions
            .assertThat(reservations)
            .isEmpty();
    }

    // ---------- Listar por cliente ----------

    @Test
    public void ReservationService_listByClient_ReturnsOnlyClientReservations() {
        // arrange
        List<ReservationDTO> expected = List.of(laterSummary, firstSummary);
        when(reservationRepository.findAllForListByClientId(ANA_ID)).thenReturn(expected);

        // act
        List<ReservationDTO> reservations = reservationService.listByClient(ANA_ID);

        // assert
        // Comprueba los DTO recibidos, sin atribuir filtrado real al mock.
        Assertions
            .assertThat(reservations)
            .containsExactlyElementsOf(expected);
        Assertions
            .assertThat(reservations)
            .extracting(ReservationDTO::getClientId)
            .containsOnly(ANA_ID);
    }

    @Test
    public void ReservationService_listByClient_NoReservationsReturnsEmpty() {
        // arrange
        when(reservationRepository.findAllForListByClientId(CLIENT_WITHOUT_RESERVATIONS_ID))
                .thenReturn(List.of());

        // act
        List<ReservationDTO> reservations = reservationService.listByClient(CLIENT_WITHOUT_RESERVATIONS_ID);

        // assert
        Assertions
            .assertThat(reservations)
            .isEmpty();
    }

    // ---------- Contar por habitación ----------

    @Test
    public void ReservationService_countByRoom_ReturnsMatchingCount() {
        // arrange
        when(reservationRepository.countByRoom_RoomId(ROOM_ID)).thenReturn(2L);

        // act
        long count = reservationService.countByRoom(ROOM_ID);

        // assert
        // El servicio debe devolver la cuenta proporcionada por el repositorio simulado.
        Assertions
            .assertThat(count)
            .isEqualTo(2L);
    }

    @Test
    public void ReservationService_countByRoom_NoReservationsReturnsZero() {
        // arrange
        when(reservationRepository.countByRoom_RoomId(ROOM_WITHOUT_RESERVATIONS_ID)).thenReturn(0L);

        // act
        long count = reservationService.countByRoom(ROOM_WITHOUT_RESERVATIONS_ID);

        // assert
        Assertions
            .assertThat(count)
            .isZero();
    }

    // ---------- Contar por servicio ----------

    @Test
    public void ReservationService_countByService_ReturnsMatchingCount() {
        // arrange
        when(reservationRepository.countByServices_ServiceId(BREAKFAST_ID)).thenReturn(2L);

        // act
        long count = reservationService.countByService(BREAKFAST_ID);

        // assert
        Assertions
            .assertThat(count)
            .isEqualTo(2L);
    }

    @Test
    public void ReservationService_countByService_NoReservationsReturnsZero() {
        // arrange
        when(reservationRepository.countByServices_ServiceId(SERVICE_WITHOUT_RESERVATIONS_ID))
                .thenReturn(0L);

        // act
        long count = reservationService.countByService(SERVICE_WITHOUT_RESERVATIONS_ID);

        // assert
        Assertions
            .assertThat(count)
            .isZero();
    }

    // ---------- Desvincular cliente ----------

    @Test
    public void ReservationService_clearClient_UnlinksMatchingReservations() {
        // arrange
        when(reservationRepository.clearClient(ANA_ID)).thenReturn(2);

        // act
        int affectedReservations = reservationService.clearClient(ANA_ID);

        // assert
        // Verifica la cuenta afectada. La persistencia se comprueba en integración.
        Assertions
            .assertThat(affectedReservations)
            .isEqualTo(2);
    }

    @Test
    public void ReservationService_clearClient_NoReservationsReturnsZero() {
        // arrange
        when(reservationRepository.clearClient(CLIENT_WITHOUT_RESERVATIONS_ID)).thenReturn(0);

        // act
        int affectedReservations = reservationService.clearClient(CLIENT_WITHOUT_RESERVATIONS_ID);

        // assert
        Assertions
            .assertThat(affectedReservations)
            .isZero();
    }

    // ---------- Consultar resumen ----------

    @Test
    public void ReservationService_findDetail_ReturnsReservationSummary() {
        // arrange
        Integer reservationId = firstReservation.getReservationId();
        when(reservationRepository.findById(reservationId)).thenReturn(Optional.of(firstReservation));

        // act
        ReservationDTO detail = reservationService.findDetail(reservationId);

        // assert
        // El servicio debe mapear la entidad, no devolverla directamente ni perder datos relacionados.
        Assertions
            .assertThat(detail)
            .isEqualTo(firstSummary);
    }

    @Test
    public void ReservationService_findDetail_MissingReservationThrowsNotFound() {
        // arrange
        Integer reservationId = -1;
        when(reservationRepository.findById(reservationId)).thenReturn(Optional.empty());

        // act
        Throwable thrown = Assertions.catchThrowable(() -> reservationService.findDetail(reservationId));

        // assert
        // Se comprueba la excepción del servicio, no una respuesta HTTP del controlador.
        Assertions
            .assertThat(thrown)
            .isInstanceOfSatisfying(ResponseStatusException.class, error -> {
            Assertions
                .assertThat(error.getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
            Assertions
                .assertThat(error.getReason())
                .isEqualTo("Reservation not found.");
        });
    }

    // ---------- Utilidades ----------

    /** DTO esperado construido sin ReservationDTO.from para comprobar ese mapeo de forma independiente. */
    private ReservationDTO newSummary(Integer id, String code, Integer clientId,
            String clientName, Integer roomNumber, LocalDate arrival) {
        return new ReservationDTO(id, code, arrival, arrival.plusDays(2), 2,
                ReservationStatus.CONFIRMED, roomNumber, 50, "Standard", clientId, clientName,
                LocalDateTime.of(2026, 5, 1, 10, 0), "https://example.com/room.jpg");
    }
}
