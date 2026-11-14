package com.example.demo.service.Integration;

import com.example.demo.dto.response.ReservationDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.Service;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.service.interfaces.ReservationService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Integra las seis consultas y operaciones básicas seleccionadas del servicio con JPA y H2.
 * Usa colaboradores reales, sin mocks. El perfil test excluye DataLoader y cada transacción
 * se revierte al terminar, por lo que las pruebas no comparten datos ni usan el archivo real.
 * No cubre edición, pagos, cancelación, check-in, check-out ni detalles financieros.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class ReservationServiceTest {

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private ReservationRepository reservationRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private Client ana;
    private Client luis;
    private Client clientWithoutReservations;
    private Room room;
    private Room roomWithoutReservations;
    private Service breakfast;
    private Service serviceWithoutReservations;
    private Reservation firstReservation;
    private Reservation laterReservation;
    private Reservation otherClientReservation;

    @BeforeEach
    public void setUp() {
        // Dos reservas de Ana comparten habitación y desayuno. La de Luis usa otros recursos.
        // Los terceros registros permiten comprobar ceros y listas vacías sin usar ids inexistentes.
        ana = saveClient("Ana", "Gómez", "1000000001", "ana@test.com");
        luis = saveClient("Luis", "Pérez", "1000000002", "luis@test.com");
        clientWithoutReservations = saveClient("Sofía", "Rojas", "1000000003", "sofia@test.com");
        RoomType roomType = saveRoomType();
        room = saveRoom(101, roomType);
        Room otherRoom = saveRoom(102, roomType);
        roomWithoutReservations = saveRoom(103, roomType);
        breakfast = saveService("Breakfast", "breakfast");
        Service spa = saveService("Spa", "spa");
        serviceWithoutReservations = saveService("Parking", "parking");
        firstReservation = saveReservation("TEST-001", ana, room, breakfast, LocalDate.of(2026, 6, 10));
        laterReservation = saveReservation("TEST-002", ana, room, breakfast, LocalDate.of(2026, 6, 20));
        otherClientReservation = saveReservation("TEST-003", luis, otherRoom, spa, LocalDate.of(2026, 6, 15));

        // Las consultas deben leer lo persistido, no los objetos que acabamos de preparar.
        flushAndClear();
    }

    // ---------- Listar reservas ----------

    @Test
    public void ReservationService_listReservations_ReturnsAllReservations() {
        // arrange
        // Las llegadas son distintas para comprobar también el orden descendente del listado.
        List<Integer> expectedIds = List.of(laterReservation.getReservationId(),
                otherClientReservation.getReservationId(), firstReservation.getReservationId());

        // act
        List<ReservationDTO> reservations = reservationService.listReservations();

        // assert
        // Incluye las reservas de ambos clientes, sin omisiones ni duplicados.
        Assertions
            .assertThat(reservations)
            .extracting(ReservationDTO::getReservationId)
                .containsExactlyElementsOf(expectedIds);
        Assertions
            .assertThat(reservations)
            .extracting(ReservationDTO::getReservationCode)
                .containsExactly("TEST-002", "TEST-003", "TEST-001");
    }

    @Test
    public void ReservationService_listReservations_NoReservationsReturnsEmpty() {
        // arrange
        // Se eliminan solo las reservas de esta prueba. Los clientes y catálogos siguen existiendo.
        reservationRepository.deleteAll();
        flushAndClear();

        // act
        List<ReservationDTO> reservations = reservationService.listReservations();

        // assert
        // La ausencia de reservas se representa con una lista vacía, no con un error.
        Assertions
            .assertThat(reservations)
            .isEmpty();
    }

    // ---------- Listar por cliente ----------

    @Test
    public void ReservationService_listByClient_ReturnsOnlyClientReservations() {
        // arrange
        Integer clientId = ana.getClientId();

        // act
        List<ReservationDTO> reservations = reservationService.listByClient(clientId);

        // assert
        // Excluye la reserva de Luis y conserva el orden de llegada descendente.
        Assertions
            .assertThat(reservations)
            .extracting(ReservationDTO::getReservationId)
                .containsExactly(laterReservation.getReservationId(), firstReservation.getReservationId());
        Assertions
            .assertThat(reservations)
            .extracting(ReservationDTO::getClientId)
                .containsOnly(clientId);
    }

    @Test
    public void ReservationService_listByClient_NoReservationsReturnsEmpty() {
        // arrange
        // El cliente existe, pero las reservas guardadas pertenecen a otros clientes.
        Integer clientId = clientWithoutReservations.getClientId();

        // act
        List<ReservationDTO> reservations = reservationService.listByClient(clientId);

        // assert
        Assertions
            .assertThat(reservations)
            .isEmpty();
    }

    // ---------- Contar por habitación ----------

    @Test
    public void ReservationService_countByRoom_ReturnsMatchingCount() {
        // arrange
        Integer roomId = room.getRoomId();

        // act
        long count = reservationService.countByRoom(roomId);

        // assert
        // Cuenta las dos reservas de la habitación 101, sin sumar la de la habitación 102.
        Assertions
            .assertThat(count)
            .isEqualTo(2L);
    }

    @Test
    public void ReservationService_countByRoom_NoReservationsReturnsZero() {
        // arrange
        Integer roomId = roomWithoutReservations.getRoomId();

        // act
        long count = reservationService.countByRoom(roomId);

        // assert
        // Una habitación existente sin reservas debe producir cero.
        Assertions
            .assertThat(count)
            .isZero();
    }

    // ---------- Contar por servicio ----------

    @Test
    public void ReservationService_countByService_ReturnsMatchingCount() {
        // arrange
        Integer serviceId = breakfast.getServiceId();

        // act
        long count = reservationService.countByService(serviceId);

        // assert
        // Solo dos reservas incluyen desayuno. La reserva con spa no debe contarse.
        Assertions
            .assertThat(count)
            .isEqualTo(2L);
    }

    @Test
    public void ReservationService_countByService_NoReservationsReturnsZero() {
        // arrange
        Integer serviceId = serviceWithoutReservations.getServiceId();

        // act
        long count = reservationService.countByService(serviceId);

        // assert
        Assertions
            .assertThat(count)
            .isZero();
    }

    // ---------- Desvincular cliente ----------

    @Test
    public void ReservationService_clearClient_UnlinksMatchingReservations() {
        // arrange
        Integer clientId = ana.getClientId();

        // act
        int affectedReservations = reservationService.clearClient(clientId);
        flushAndClear();

        // assert
        // Conserva las reservas y sus datos. Solo elimina la relación con Ana.
        Assertions
            .assertThat(affectedReservations)
            .isEqualTo(2);
        Reservation first = reservationRepository
            .findById(firstReservation.getReservationId())
            .orElseThrow();
        Reservation later = reservationRepository
            .findById(laterReservation.getReservationId())
            .orElseThrow();
        Reservation other = reservationRepository
            .findById(otherClientReservation.getReservationId())
            .orElseThrow();
        Assertions
            .assertThat(first.getClient())
            .isNull();
        Assertions
            .assertThat(later.getClient())
            .isNull();
        Assertions
            .assertThat(first.getReservationCode())
            .isEqualTo("TEST-001");
        Assertions
            .assertThat(first
            .getRoom()
            .getRoomId())
            .isEqualTo(room.getRoomId());
        Assertions
            .assertThat(first.getStatus())
            .isEqualTo(ReservationStatus.CONFIRMED);
        Assertions
            .assertThat(first.getServices())
            .extracting(Service::getServiceId)
                .containsExactly(breakfast.getServiceId());
        Assertions
            .assertThat(other
            .getClient()
            .getClientId())
            .isEqualTo(luis.getClientId());
        Assertions
            .assertThat(reservationRepository.count())
            .isEqualTo(3L);
        Assertions
            .assertThat(entityManager.find(Client.class, clientId))
            .isNotNull();
    }

    @Test
    public void ReservationService_clearClient_NoReservationsReturnsZero() {
        // arrange
        Integer clientId = clientWithoutReservations.getClientId();

        // act
        int affectedReservations = reservationService.clearClient(clientId);
        flushAndClear();

        // assert
        // Ninguna asociación debe cambiar cuando el cliente no tiene reservas.
        Assertions
            .assertThat(affectedReservations)
            .isZero();
        Assertions
            .assertThat(reservationRepository.count())
            .isEqualTo(3L);
        Reservation first = reservationRepository
            .findById(firstReservation.getReservationId())
            .orElseThrow();
        Reservation later = reservationRepository
            .findById(laterReservation.getReservationId())
            .orElseThrow();
        Reservation other = reservationRepository
            .findById(otherClientReservation.getReservationId())
            .orElseThrow();
        Assertions
            .assertThat(first
            .getClient()
            .getClientId())
            .isEqualTo(ana.getClientId());
        Assertions
            .assertThat(later
            .getClient()
            .getClientId())
            .isEqualTo(ana.getClientId());
        Assertions
            .assertThat(other
            .getClient()
            .getClientId())
            .isEqualTo(luis.getClientId());
    }

    // ---------- Consultar resumen ----------

    @Test
    public void ReservationService_findDetail_ReturnsReservationSummary() {
        // arrange
        Integer reservationId = firstReservation.getReservationId();

        // act
        ReservationDTO detail = reservationService.findDetail(reservationId);

        // assert
        // Verifica el mapeo del resumen, incluidas las relaciones con cliente y habitación.
        Assertions
            .assertThat(detail.getReservationId())
            .isEqualTo(reservationId);
        Assertions
            .assertThat(detail.getReservationCode())
            .isEqualTo("TEST-001");
        Assertions
            .assertThat(detail.getCheckInDate())
            .isEqualTo(LocalDate.of(2026, 6, 10));
        Assertions
            .assertThat(detail.getCheckOutDate())
            .isEqualTo(LocalDate.of(2026, 6, 12));
        Assertions
            .assertThat(detail.getGuestCount())
            .isEqualTo(2);
        Assertions
            .assertThat(detail.getStatus())
            .isEqualTo(ReservationStatus.CONFIRMED);
        Assertions
            .assertThat(detail.getRoomNumber())
            .isEqualTo(101);
        Assertions
            .assertThat(detail.getRoomTypeId())
            .isEqualTo(room
            .getRoomType()
            .getRoomTypeId());
        Assertions
            .assertThat(detail.getRoomTypeName())
            .isEqualTo("Standard");
        Assertions
            .assertThat(detail.getClientId())
            .isEqualTo(ana.getClientId());
        Assertions
            .assertThat(detail.getClientName())
            .isEqualTo("Ana Gómez");
        Assertions
            .assertThat(detail.getCreatedAt())
            .isEqualTo(LocalDateTime.of(2026, 5, 1, 10, 0));
        Assertions
            .assertThat(detail.getRoomTypeMainPhoto())
            .isEqualTo("https://example.com/room.jpg");
    }

    @Test
    public void ReservationService_findDetail_MissingReservationThrowsNotFound() {
        // arrange
        // Los identificadores generados son positivos, por lo que este no puede coincidir.
        Integer reservationId = -1;

        // act
        Throwable thrown = Assertions.catchThrowable(() -> reservationService.findDetail(reservationId));

        // assert
        // El servicio lanza una excepción. La respuesta HTTP corresponde a la capa web.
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

    /** Guarda un cliente válido. Sus identificadores se obtienen de H2 y nunca se presuponen. */
    private Client saveClient(String name, String lastName, String nationalId, String email) {
        Client client = Client
            .builder()
                .name(name)
                .lastName(lastName)
                .nationalId(nationalId)
                .phone("3000000000")
                .email(email)
                .password("password123")
                .user(com
                    .example
                    .demo
                    .entities
                    .User
                    .builder()
                    .email(email)
                    .password("password123")
                    .build())
                .build();
        entityManager.persist(client);
        return client;
    }

    private RoomType saveRoomType() {
        RoomType type = RoomType
            .builder()
                .name("Standard")
                .description("Standard room")
                .nightlyPrice(new BigDecimal("250000.00"))
                .maxCapacity(2)
                .mainPhoto("https://example.com/room.jpg")
                .build();
        entityManager.persist(type);
        return type;
    }

    private Room saveRoom(Integer number, RoomType type) {
        Room savedRoom = Room
            .builder()
                .number(number)
                .floor(1)
                .status(RoomStatus.AVAILABLE)
                .roomType(type)
                .build();
        entityManager.persist(savedRoom);
        return savedRoom;
    }

    private Service saveService(String name, String urlName) {
        Service service = Service
            .builder()
                .name(name)
                .urlName(urlName)
                .description(name)
                .price(new BigDecimal("50000.00"))
                .category("Extras")
                .mainImageUrl("https://example.com/service.jpg")
                .build();
        entityManager.persist(service);
        return service;
    }

    /** Fechas fijas y estancias separadas hacen reproducibles las consultas sin depender del día actual. */
    private Reservation saveReservation(String code, Client client, Room assignedRoom,
            Service service, LocalDate arrival) {
        Reservation reservation = Reservation
            .builder()
                .reservationCode(code)
                .client(client)
                .room(assignedRoom)
                .services(new ArrayList<>(List.of(service)))
                .checkInDate(arrival)
                .checkOutDate(arrival.plusDays(2))
                .guestCount(2)
                .nightlyPrice(new BigDecimal("250000.00"))
                .status(ReservationStatus.CONFIRMED)
                .createdAt(LocalDateTime.of(2026, 5, 1, 10, 0))
                .build();
        entityManager.persist(reservation);
        return reservation;
    }

    /**
     * Ejecuta SQL pendiente sin confirmar la transacción y retira las entidades del contexto.
     * Clear no borra registros. Las lecturas posteriores consultan nuevamente la base de datos.
     */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
