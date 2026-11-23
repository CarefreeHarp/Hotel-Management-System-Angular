package com.example.demo.service.Integration;

import com.example.demo.dto.request.BookingRoomReferenceDTO;
import com.example.demo.dto.request.ClientReferenceDTO;
import com.example.demo.dto.request.RoomHoldRequestDTO;
import com.example.demo.dto.request.RoomTypeReferenceDTO;
import com.example.demo.dto.response.RoomHoldDTO;
import com.example.demo.dto.response.RoomTypeAvailabilityDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.repository.RoomHoldRepository;
import com.example.demo.service.BookingService;
import com.example.demo.service.RoleService;
import com.example.demo.service.TimeService;
import com.example.demo.service.interfaces.ReservationService;
import com.example.demo.support.HotelFixtures;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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
 * I02. La retención de 15 minutos protege la habitación que un cliente está pagando: nadie más puede
 * comprarla, al vencer se libera y reservarla la consume. Servicios y consultas reales sobre H2.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class RoomInventoryTest {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private RoomHoldRepository holds;

    @Autowired
    private TimeService timeService;

    @Autowired
    private RoleService roleService;

    @PersistenceContext
    private EntityManager entityManager;

    private HotelFixtures fixtures;
    private Client ana;
    private Client bruno;
    private LocalDate checkIn;

    @BeforeEach
    public void setUp() {
        fixtures = new HotelFixtures(entityManager, roleService, null);
        ana = fixtures.client("Ana");
        bruno = fixtures.client("Bruno");
        checkIn = timeService
            .getCurrentDate()
            .plusDays(10);
    }

    // ---------- I02. Retención de 15 minutos ----------

    @Test
    public void RoomHold_lastRoomHeldByAna_IsNotSoldToBruno() {
        // arrange
        // Un tipo con una sola habitación. Ana la elige en el plano y pasa a pagar.
        RoomType suite = fixtures.roomType("Held suite", "400000.00", 2);
        Room only = fixtures.room(suite, RoomStatus.AVAILABLE);
        flushAndClear();
        RoomHoldDTO hold = bookingService.holdRoom(holdRequest(ana, suite));
        flushAndClear();

        // act + assert
        // Mientras dura la retención, la búsqueda no la ofrece y Bruno no puede reservarla.
        Assertions
            .assertThat(hold.roomId())
            .isEqualTo(only.getRoomId());
        Assertions
            .assertThat(availableRooms(suite, 2))
            .isZero();
        Assertions
            .assertThatThrownBy(() -> bookingService.createReservation(request(bruno, suite, checkIn, checkIn.plusDays(2))))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(error -> Assertions
                .assertThat(((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    public void RoomHold_sameSelectionAgain_KeepsTheOriginalExpiration() {
        // arrange
        // Ana vuelve atrás y elige lo mismo: recargar no debe regalarle 15 minutos más.
        RoomType suite = fixtures.roomType("Held suite", "400000.00", 2);
        fixtures.room(suite, RoomStatus.AVAILABLE);
        flushAndClear();
        RoomHoldDTO first = bookingService.holdRoom(holdRequest(ana, suite));
        flushAndClear();

        // act
        RoomHoldDTO again = bookingService.holdRoom(holdRequest(ana, suite));

        // assert
        Assertions
            .assertThat(again.roomId())
            .isEqualTo(first.roomId());
        // La base guarda microsegundos: se compara con un margen de un milisegundo.
        Assertions
            .assertThat(again.expiresAt())
            .isCloseTo(first.expiresAt(), Assertions.within(1, ChronoUnit.MILLIS));
        Assertions
            .assertThat(first.expiresAt())
            .isBetween(Instant
                .now()
                .plusSeconds(14 * 60), Instant
                .now()
                .plusSeconds(15 * 60 + 5));
    }

    @Test
    public void RoomHold_expiredHold_ReleasesTheRoomForOthers() {
        // arrange
        RoomType suite = fixtures.roomType("Held suite", "400000.00", 2);
        Room only = fixtures.room(suite, RoomStatus.AVAILABLE);
        flushAndClear();
        bookingService.holdRoom(holdRequest(ana, suite));
        flushAndClear();
        // Pasaron los 15 minutos sin que Ana pagara.
        entityManager
            .createQuery("UPDATE RoomHold hold SET hold.expiresAt = :expired WHERE hold.clientId = :clientId")
            .setParameter("expired", Instant
                .now()
                .minusSeconds(1))
            .setParameter("clientId", ana.getClientId())
            .executeUpdate();
        flushAndClear();

        // act
        Integer brunoReservation = bookingService
            .createReservation(request(bruno, suite, checkIn, checkIn.plusDays(2)))
            .reservation()
            .getReservationId();
        flushAndClear();

        // assert
        Assertions
            .assertThat(reservationRepository
                .findById(brunoReservation)
                .orElseThrow()
                .getRoom()
                .getRoomId())
            .isEqualTo(only.getRoomId());
    }

    @Test
    public void RoomHold_anaBooksHerHeldRoom_TheHoldIsConsumed() {
        // arrange
        RoomType suite = fixtures.roomType("Held suite", "400000.00", 2);
        Room only = fixtures.room(suite, RoomStatus.AVAILABLE);
        flushAndClear();
        bookingService.holdRoom(holdRequest(ana, suite));
        flushAndClear();

        // act
        // Su propia retención no la bloquea: reserva la habitación que eligió.
        Integer reservationId = bookingService
            .createReservation(request(ana, suite, checkIn, checkIn.plusDays(2)))
            .reservation()
            .getReservationId();
        flushAndClear();

        // assert
        Assertions
            .assertThat(reservationRepository
                .findById(reservationId)
                .orElseThrow()
                .getRoom()
                .getRoomId())
            .isEqualTo(only.getRoomId());
        Assertions
            .assertThat(holds.findByClientId(ana.getClientId()))
            .isEmpty();
    }

    // ---------- Utilidades ----------

    private int availableRooms(RoomType type, int guests) {
        return bookingService
            .listAvailableRoomTypes(checkIn, checkIn.plusDays(2), guests)
            .stream()
            .filter(option -> option
                .roomType()
                .getRoomTypeId()
                .equals(type.getRoomTypeId()))
            .mapToInt(RoomTypeAvailabilityDTO::availableRooms)
            .sum();
    }

    private static Reservation request(Client client, RoomType type, LocalDate arrival, LocalDate departure) {
        return Reservation
            .builder()
                .client(Client
                    .builder()
                        .clientId(client.getClientId())
                        .build())
                .room(Room
                    .builder()
                        .roomType(RoomType
                            .builder()
                                .roomTypeId(type.getRoomTypeId())
                                .build())
                        .build())
                .checkInDate(arrival)
                .checkOutDate(departure)
                .guestCount(1)
                .build();
    }

    /** Lo que envía el plano al elegir el tipo con asignación automática. */
    private RoomHoldRequestDTO holdRequest(Client client, RoomType type) {
        return new RoomHoldRequestDTO(checkIn, checkIn.plusDays(2), 2, new ClientReferenceDTO(client.getClientId()),
                new BookingRoomReferenceDTO(new RoomTypeReferenceDTO(type.getRoomTypeId()), null, true));
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
