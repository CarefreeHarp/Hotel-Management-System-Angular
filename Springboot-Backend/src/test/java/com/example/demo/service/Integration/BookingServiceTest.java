package com.example.demo.service.Integration;

import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Folio;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.enums.FolioStatus;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.FolioRepository;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.service.BookingService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
 * Integra la creación de reservas con disponibilidad real, asignación de habitación y folio en H2.
 * Cubre disponibilidad, un cruce con alternativa y la ocupación de todas las habitaciones del tipo.
 * No añade servicios ni pagos iniciales. No cubre la coincidencia entre salida y nueva llegada.
 * El perfil test excluye DataLoader y cada prueba revierte su transacción, incluidos sus datos iniciales.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class BookingServiceTest {

    private static final BigDecimal NIGHTLY_PRICE = new BigDecimal("250000.00");
    private static final BigDecimal STAY_TOTAL = new BigDecimal("500000.00");

    @Autowired
    private BookingService bookingService;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private FolioRepository folioRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private Client client;
    private RoomType roomType;
    private Room firstRoom;
    private Room secondRoom;
    private LocalDate checkIn;
    private LocalDate checkOut;

    @BeforeEach
    public void setUp() {
        // La llegada se calcula una vez por caso para cumplir las reglas de nuevas reservas.
        checkIn = LocalDate
            .now()
            .plusDays(10);
        checkOut = checkIn.plusDays(2);
        client = Client
            .builder()
                .name("Ana")
                .lastName("Gómez")
                .nationalId("1000000001")
                .phone("3000000000")
                .email("ana.booking@test.com")
                .password("password123")
                .user(com
                    .example
                    .demo
                    .entities
                    .User
                    .builder()
                    .email("ana.booking@test.com")
                    .password("password123")
                    .build())
                .build();
        entityManager.persist(client);
        roomType = RoomType
            .builder()
                .name("Standard booking")
                .description("Standard room for booking tests")
                .nightlyPrice(NIGHTLY_PRICE)
                .maxCapacity(2)
                .mainPhoto("https://example.com/room.jpg")
                .build();
        entityManager.persist(roomType);
        firstRoom = saveRoom(101);
        secondRoom = saveRoom(102);
        flushAndClear();
    }

    // ---------- Crear reserva ----------

    @Test
    public void BookingService_createReservation_AvailableRoomCreatesReservationAndFolio() {
        // arrange
        // Ambas habitaciones están libres. El orden por número determina la primera asignación.
        Reservation input = newRequest();

        // act
        ReservationDetailDTO result = bookingService.createReservation(input);
        flushAndClear();

        // assert
        // La creación sin pago queda pendiente y guarda un único folio con el saldo de dos noches.
        Reservation stored = reservationRepository
            .findById(result
            .reservation()
            .getReservationId())
            .orElseThrow();
        Assertions
            .assertThat(stored
            .getRoom()
            .getRoomId())
            .isEqualTo(firstRoom.getRoomId());
        Assertions
            .assertThat(stored
            .getClient()
            .getClientId())
            .isEqualTo(client.getClientId());
        Assertions
            .assertThat(stored.getCheckInDate())
            .isEqualTo(checkIn);
        Assertions
            .assertThat(stored.getCheckOutDate())
            .isEqualTo(checkOut);
        Assertions
            .assertThat(stored.getGuestCount())
            .isEqualTo(2);
        Assertions
            .assertThat(stored.getStatus())
            .isEqualTo(ReservationStatus.PENDING);
        Assertions
            .assertThat(stored.getNightlyPrice())
            .isEqualByComparingTo(NIGHTLY_PRICE);
        Assertions
            .assertThat(stored.getReservationCode())
            .startsWith("ATL-");
        Assertions
            .assertThat(stored.getCreatedAt())
            .isNotNull();
        Assertions
            .assertThat(reservationRepository.count())
            .isEqualTo(1L);
        Folio folio = folioRepository
            .findByReservation_ReservationId(stored.getReservationId())
            .orElseThrow();
        Assertions
            .assertThat(folio.getStatus())
            .isEqualTo(FolioStatus.PENDING);
        Assertions
            .assertThat(folio.getFolioId())
            .isEqualTo(result.folioId());
        Assertions
            .assertThat(folioRepository.count())
            .isEqualTo(1L);
        Assertions
            .assertThat(result
            .reservation()
            .getRoomNumber())
            .isEqualTo(101);
        Assertions
            .assertThat(result.nights())
            .isEqualTo(2L);
        Assertions
            .assertThat(result.total())
            .isEqualByComparingTo(STAY_TOTAL);
        Assertions
            .assertThat(result.balance())
            .isEqualByComparingTo(STAY_TOTAL);
        Assertions
            .assertThat(result.payments())
            .isEmpty();
    }

    @Test
    public void BookingService_createReservation_OverlappingReservationUsesAnotherRoom() {
        // arrange
        // La reserva existente ocupa parte de la estancia pedida en la habitación 101.
        Reservation existing = saveOverlappingReservation("EXISTING-101", firstRoom);
        flushAndClear();
        Reservation input = newRequest();

        // act
        ReservationDetailDTO result = bookingService.createReservation(input);
        flushAndClear();

        // assert
        // Asigna la habitación 102 sin modificar ni reemplazar la reserva que ya existía.
        Reservation stored = reservationRepository
            .findById(result
            .reservation()
            .getReservationId())
            .orElseThrow();
        Reservation original = reservationRepository
            .findById(existing.getReservationId())
            .orElseThrow();
        Assertions
            .assertThat(stored
            .getRoom()
            .getRoomId())
            .isEqualTo(secondRoom.getRoomId());
        Assertions
            .assertThat(stored.getStatus())
            .isEqualTo(ReservationStatus.PENDING);
        Assertions
            .assertThat(original
            .getRoom()
            .getRoomId())
            .isEqualTo(firstRoom.getRoomId());
        Assertions
            .assertThat(original.getCheckInDate())
            .isEqualTo(checkIn.minusDays(1));
        Assertions
            .assertThat(original.getCheckOutDate())
            .isEqualTo(checkIn.plusDays(1));
        Assertions
            .assertThat(original.getStatus())
            .isEqualTo(ReservationStatus.CONFIRMED);
        Assertions
            .assertThat(reservationRepository.count())
            .isEqualTo(2L);
        Assertions
            .assertThat(folioRepository.findByReservation_ReservationId(stored.getReservationId()))
            .isPresent();
        Assertions
            .assertThat(folioRepository.count())
            .isEqualTo(1L);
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
        // Todas las habitaciones del tipo tienen un cruce real en la base de datos.
        Reservation firstExisting = saveOverlappingReservation("EXISTING-101", firstRoom);
        Reservation secondExisting = saveOverlappingReservation("EXISTING-102", secondRoom);
        flushAndClear();
        Reservation input = newRequest();

        // act
        Throwable thrown = Assertions.catchThrowable(() -> bookingService.createReservation(input));

        // assert
        // El servicio informa el conflicto antes de guardar una nueva reserva o crear su folio.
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
        flushAndClear();
        Assertions
            .assertThat(reservationRepository.findAll())
            .extracting(Reservation::getReservationId)
                .containsExactlyInAnyOrder(firstExisting.getReservationId(), secondExisting.getReservationId());
        Assertions
            .assertThat(folioRepository.count())
            .isZero();
    }

    // ---------- Utilidades ----------

    private Room saveRoom(Integer number) {
        Room room = Room
            .builder()
                .number(number)
                .floor(1)
                .status(RoomStatus.AVAILABLE)
                .roomType(roomType)
                .build();
        entityManager.persist(room);
        return room;
    }

    /** La petición selecciona un tipo. La habitación física la decide BookingService. */
    private Reservation newRequest() {
        return Reservation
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
    }

    /** Una reserva confirmada que cruza parcialmente bloquea esa habitación para toda la búsqueda. */
    private Reservation saveOverlappingReservation(String code, Room room) {
        Reservation existing = Reservation
            .builder()
                .reservationCode(code)
                .client(client)
                .room(room)
                .checkInDate(checkIn.minusDays(1))
                .checkOutDate(checkIn.plusDays(1))
                .guestCount(2)
                .nightlyPrice(NIGHTLY_PRICE)
                .status(ReservationStatus.CONFIRMED)
                .createdAt(LocalDateTime.now())
                .build();
        entityManager.persist(existing);
        return existing;
    }

    /** Ejecuta el SQL sin commit y descarta la caché de primer nivel, sin borrar registros de H2. */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
