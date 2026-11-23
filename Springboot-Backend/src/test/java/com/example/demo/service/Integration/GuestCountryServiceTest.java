package com.example.demo.service.Integration;

import static org.assertj.core.api.Assertions.entry;

import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.User;
import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.service.BookingService;
import com.example.demo.service.GuestCountryService;
import com.example.demo.service.TimeService;
import com.example.demo.service.interfaces.ClientService;
import com.example.demo.service.interfaces.ReservationService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recorre el origen de los huéspedes con servicios reales, JPA y H2: reserva, check-in, check-out,
 * correcciones del personal y del titular, y la agregación pública. Cada transacción se revierte al
 * terminar. En todos los pasos la suma por país es guestCount y ningún huésped cuenta dos veces.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class GuestCountryServiceTest {

    private static final BigDecimal NIGHTLY_PRICE = new BigDecimal("250000.00");

    @Autowired
    private BookingService bookingService;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private ClientService clientService;

    @Autowired
    private GuestCountryService guestCountryService;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private TimeService timeService;

    @PersistenceContext
    private EntityManager entityManager;

    private Client ana;
    private RoomType suite;
    private Room room;
    private LocalDate today;

    @BeforeEach
    public void setUp() {
        // Fechas relativas al reloj de la aplicación: el check-in exige que la estancia incluya hoy.
        today = timeService.getCurrentDate();
        ana = saveClient("Ana", "1000000101", "ana.origin@test.com", "CO");
        suite = RoomType
            .builder()
                .name("Suite origins")
                .description("Suite for guest origin tests")
                .nightlyPrice(NIGHTLY_PRICE)
                .maxCapacity(4)
                .mainPhoto("https://example.com/suite.jpg")
                .build();
        entityManager.persist(suite);
        room = Room
            .builder()
                .number(701)
                .floor(7)
                .status(RoomStatus.AVAILABLE)
                .activationStatus(ActivationStatus.ACTIVE)
                .roomType(suite)
                .build();
        entityManager.persist(room);
        flushAndClear();
    }

    // ---------- Reserva nueva ----------

    @Test
    public void GuestCountry_createReservation_AllGuestsTakeTheHolderCountry() {
        // act
        Integer id = book(3, today.plusDays(5), today.plusDays(7), false);
        flushAndClear();

        // assert
        // Los tres huéspedes toman el país de Ana. Una reserva pendiente todavía no aparece en el mapa.
        Assertions
            .assertThat(origins(id))
            .containsExactly(entry("CO", 3));
        Assertions
            .assertThat(guestCountryService.guestsByCountry())
            .isEmpty();
    }

    // ---------- Estancias que cuentan ----------

    @Test
    public void GuestCountry_checkInAndCheckOut_CountEachGuestOnce() {
        // arrange
        // Pago completo: la reserva queda confirmada y puede salir sin saldo pendiente.
        Integer id = book(3, today, today.plusDays(2), true);
        flushAndClear();

        // act + assert
        reservationService.checkIn(id);
        flushAndClear();
        Assertions
            .assertThat(guestCountryService.guestsByCountry())
            .containsExactly(entry("CO", 3L));

        reservationService.checkOut(id);
        flushAndClear();
        // El check-out solo cambia el estado de la misma reserva: siguen siendo tres huéspedes, no seis.
        Assertions
            .assertThat(guestCountryService.guestsByCountry())
            .containsExactly(entry("CO", 3L));
        Assertions
            .assertThat(guestCountryService
                .publicCountries()
                .countries())
            .containsExactly("CO");
    }

    @Test
    public void GuestCountry_staffStatusCorrections_DoNotDuplicateGuests() {
        // arrange
        Integer id = book(3, today, today.plusDays(2), true);
        reservationService.checkIn(id);
        reservationService.checkOut(id);
        flushAndClear();

        // act
        // El personal corrige el estado dos veces sobre la misma estancia.
        reservationService.updateReservation(id, staffInput(3, today, today.plusDays(2), ReservationStatus.CHECKED_IN));
        flushAndClear();
        reservationService.updateReservation(id, staffInput(3, today, today.plusDays(2), ReservationStatus.CHECKED_OUT));
        flushAndClear();

        // assert
        Assertions
            .assertThat(guestCountryService.guestsByCountry())
            .containsExactly(entry("CO", 3L));
        Assertions
            .assertThat(originRows(id))
            .isEqualTo(1L);
    }

    @Test
    public void GuestCountry_staffGuestCountCorrections_KeepSumEqualToGuestCount() {
        // arrange
        // Un grupo corregido a mano: un huésped de Colombia, uno de México y uno sin informar.
        Integer id = book(3, today.plusDays(5), today.plusDays(7), false);
        flushAndClear();
        Reservation group = reservationRepository
            .findById(id)
            .orElseThrow();
        group
            .getGuestOrigins()
            .clear();
        group
            .getGuestOrigins()
            .putAll(Map.of("CO", 1, "MX", 1, "ZZ", 1));
        flushAndClear();

        // act + assert
        // Sube a 4: la plaza nueva toma el país de Ana y se suma a su fila.
        reservationService.updateReservation(id, staffInput(4, today.plusDays(5), today.plusDays(7), ReservationStatus.PENDING));
        flushAndClear();
        Assertions
            .assertThat(origins(id))
            .containsOnly(entry("CO", 2), entry("MX", 1), entry("ZZ", 1));

        // Baja a 2: primero sale el «sin informar» y después una plaza del titular.
        reservationService.updateReservation(id, staffInput(2, today.plusDays(5), today.plusDays(7), ReservationStatus.PENDING));
        flushAndClear();
        Assertions
            .assertThat(origins(id))
            .containsOnly(entry("CO", 1), entry("MX", 1));
        Assertions
            .assertThat(reservationRepository
                .findById(id)
                .orElseThrow()
                .getGuestCount())
            .isEqualTo(2);
    }

    // ---------- Corrección del país del titular ----------

    @Test
    public void GuestCountry_profileCountryCorrection_MovesOpenStaysWithoutDuplicates() {
        // arrange
        // Estancia abierta con un acompañante mexicano y una estancia ya terminada.
        Integer open = book(3, today.plusDays(5), today.plusDays(7), false);
        flushAndClear();
        Reservation openStay = reservationRepository
            .findById(open)
            .orElseThrow();
        openStay
            .getGuestOrigins()
            .clear();
        openStay
            .getGuestOrigins()
            .putAll(Map.of("CO", 2, "MX", 1));
        Integer finished = saveStay("ORIGIN-OLD", ReservationStatus.CHECKED_OUT, Map.of("CO", 2));
        flushAndClear();

        // act
        // Ana corrige su país: era de México.
        clientService.updateProfile(ana.getClientId(), profileInput("MX"));
        flushAndClear();

        // assert
        // La estancia abierta suma a sus dos huéspedes con el que ya venía de México: una sola fila MX.
        Assertions
            .assertThat(origins(open))
            .containsExactly(entry("MX", 3));
        Assertions
            .assertThat(originRows(open))
            .isEqualTo(1L);
        // La estancia terminada conserva el dato con el que se registró.
        Assertions
            .assertThat(origins(finished))
            .containsExactly(entry("CO", 2));
    }

    // ---------- Agregación pública ----------

    @Test
    public void GuestCountry_publicCountries_OnlyCountedStaysAndKnownCountries() {
        // arrange
        saveStay("ORIGIN-01", ReservationStatus.CHECKED_OUT, Map.of("ZZ", 2));
        saveStay("ORIGIN-02", ReservationStatus.CANCELLED, Map.of("FR", 2));
        saveStay("ORIGIN-03", ReservationStatus.PENDING, Map.of("DE", 1));
        saveStay("ORIGIN-04", ReservationStatus.NO_SHOW, Map.of("IT", 1));
        saveStay("ORIGIN-05", ReservationStatus.CHECKED_IN, Map.of("JP", 1, "CO", 1));
        saveStay("ORIGIN-06", ReservationStatus.CHECKED_OUT, Map.of("CO", 2));
        flushAndClear();

        // act
        Map<String, Long> totals = guestCountryService.guestsByCountry();

        // assert
        // Solo cuentan CHECKED_IN y CHECKED_OUT. El total incluye ZZ; la respuesta pública no.
        Assertions
            .assertThat(totals)
            .containsExactly(entry("CO", 3L), entry("JP", 1L), entry("ZZ", 2L));
        Assertions
            .assertThat(guestCountryService
                .publicCountries()
                .countries())
            .containsExactly("CO", "JP");
    }

    @Test
    public void GuestCountry_reservationWithoutOrigins_CountsGuestsAsUnknown() {
        // act
        // Igual que los ejemplos históricos: se guarda sin desglose de países.
        Integer id = saveStay("ORIGIN-HISTORIC", ReservationStatus.CHECKED_OUT, Map.of());
        flushAndClear();

        // assert
        Assertions
            .assertThat(origins(id))
            .containsExactly(entry("ZZ", 2));
        Assertions
            .assertThat(guestCountryService
                .publicCountries()
                .countries())
            .isEmpty();
    }

    // ---------- Datos de prueba ----------

    private Client saveClient(String name, String nationalId, String email, String countryCode) {
        Client client = Client
            .builder()
                .name(name)
                .lastName("Origen")
                .nationalId(nationalId)
                .phone("3000000000")
                .email(email)
                .password("password123")
                .countryCode(countryCode)
                .user(User
                    .builder()
                    .email(email)
                    .password("password123")
                    .build())
                .build();
        entityManager.persist(client);
        return client;
    }

    /** Reserva por el flujo real. Con paid, la tarjeta cubre el total y la reserva queda confirmada. */
    private Integer book(int guests, LocalDate checkIn, LocalDate checkOut, boolean paid) {
        Reservation input = Reservation
            .builder()
                .client(Client
                    .builder()
                    .clientId(ana.getClientId())
                    .build())
                .room(Room
                    .builder()
                        .roomType(RoomType
                            .builder()
                            .roomTypeId(suite.getRoomTypeId())
                            .build())
                        .build())
                .checkInDate(checkIn)
                .checkOutDate(checkOut)
                .guestCount(guests)
                .build();
        if (paid) {
            long nights = checkOut.toEpochDay() - checkIn.toEpochDay();
            input.setInitialPayment(Payment
                .builder()
                    .amount(NIGHTLY_PRICE.multiply(BigDecimal.valueOf(nights)))
                    .cardholderName("Ana Origen")
                    .cardNumber("4111111111111111")
                    .expiryDate(timeService
                        .getCurrentYearMonth()
                        .plusYears(2)
                        .format(DateTimeFormatter.ofPattern("MM/yy")))
                    .securityCode("123")
                    .build());
        }
        ReservationDetailDTO detail = bookingService.createReservation(input);
        return detail
            .reservation()
            .getReservationId();
    }

    /** Edición del personal: mismo tipo de habitación y sin servicios, con el estado indicado. */
    private Reservation staffInput(int guests, LocalDate checkIn, LocalDate checkOut, ReservationStatus status) {
        return Reservation
            .builder()
                .room(Room
                    .builder()
                        .roomType(RoomType
                            .builder()
                            .roomTypeId(suite.getRoomTypeId())
                            .build())
                        .build())
                .checkInDate(checkIn)
                .checkOutDate(checkOut)
                .guestCount(guests)
                .status(status)
                .services(new ArrayList<>())
                .build();
    }

    /** Mismos datos de Ana con otro país, como los envía el formulario de perfil. */
    private Client profileInput(String countryCode) {
        Client input = new Client();
        input.setName("Ana");
        input.setLastName("Origen");
        input.setNationalId("1000000101");
        input.setPhone("3000000000");
        input.setEmail("ana.origin@test.com");
        input.setCountryCode(countryCode);
        return input;
    }

    /** Estancia guardada directamente, sin folio: la agregación solo lee estado y desglose. */
    private Integer saveStay(String code, ReservationStatus status, Map<String, Integer> origins) {
        Reservation reservation = Reservation
            .builder()
                .reservationCode(code)
                .client(entityManager.find(Client.class, ana.getClientId()))
                .room(entityManager.find(Room.class, room.getRoomId()))
                .checkInDate(LocalDate.of(2026, 3, 10))
                .checkOutDate(LocalDate.of(2026, 3, 12))
                .guestCount(origins.isEmpty() ? 2 : origins
                    .values()
                    .stream()
                    .mapToInt(Integer::intValue)
                    .sum())
                .nightlyPrice(NIGHTLY_PRICE)
                .status(status)
                .createdAt(LocalDateTime.of(2026, 2, 1, 10, 0))
                .guestOrigins(new HashMap<>(origins))
                .build();
        entityManager.persist(reservation);
        return reservation.getReservationId();
    }

    private Map<String, Integer> origins(Integer reservationId) {
        return new HashMap<>(reservationRepository
            .findById(reservationId)
            .orElseThrow()
            .getGuestOrigins());
    }

    /** Filas guardadas para la reserva: una por país, nunca dos del mismo. */
    private long originRows(Integer reservationId) {
        return ((Number) entityManager
            .createNativeQuery("SELECT COUNT(*) FROM reservation_guest_origin WHERE reservation_id = ?1")
            .setParameter(1, reservationId)
            .getSingleResult()).longValue();
    }

    /** Ejecuta el SQL pendiente sin confirmar la transacción y relee desde H2 en el siguiente paso. */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
