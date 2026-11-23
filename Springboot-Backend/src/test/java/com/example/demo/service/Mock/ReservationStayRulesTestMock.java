package com.example.demo.service.Mock;

import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.Service;
import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.OperatorRepository;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.repository.RoomRepository;
import com.example.demo.repository.RoomTypeRepository;
import com.example.demo.repository.ServiceRepository;
import com.example.demo.service.ReservationBillingService;
import com.example.demo.service.ReservationNotificationService;
import com.example.demo.service.ReservationRules;
import com.example.demo.service.ReservationServiceImpl;
import com.example.demo.service.TimeService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * U04 y U05. Cuándo recepción puede hacer el check-in y el check-out. Usa el servicio y las reglas
 * reales; la reserva bloqueada, el saldo y los avisos son respuestas simuladas.
 * El reloj del hotel queda fijo en el 15/06/2026 a las 10:00.
 */
@ExtendWith(MockitoExtension.class)
public class ReservationStayRulesTestMock {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 15);
    private static final Integer RESERVATION_ID = 50;
    private static final Integer CLIENT_ID = 10;
    private static final Integer OPERATOR_ID = 30;

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private RoomTypeRepository roomTypeRepository;

    @Mock
    private ServiceRepository serviceRepository;

    @Mock
    private ReservationBillingService billingService;

    @Mock
    private OperatorRepository operatorRepository;

    @Mock
    private ReservationNotificationService notifications;

    private ReservationServiceImpl reservationService;
    private RoomType roomType;
    private Service spa;
    private Service laundry;

    @BeforeEach
    public void setUp() {
        TimeService timeService = Mockito.spy(new TimeService(event -> { }));
        Mockito
            .lenient()
            .doReturn(TODAY.atTime(10, 0))
            .when(timeService)
            .getCurrentDateTime();
        reservationService = new ReservationServiceImpl(
            timeService,
            reservationRepository,
            roomRepository,
            roomTypeRepository,
            new ReservationRules(timeService, serviceRepository),
            billingService,
            operatorRepository,
            notifications
        );
        roomType = RoomType
            .builder()
                .roomTypeId(20)
                .name("Deluxe")
                .nightlyPrice(new BigDecimal("250000.00"))
                .maxCapacity(2)
                .build();
        spa = service(4, "Signature spa");
        laundry = service(5, "Laundry");
    }

    // ---------- U04. Check-in ----------

    @ParameterizedTest(name = "llegada hace {0} días se registra")
    @CsvSource({ "0", "1" })
    public void ReservationService_checkIn_ConfirmedArrivalOccupiesTheRoom(int daysLate) {
        // arrange
        // Llegada de hoy y llegada atrasada cuya estancia todavía no termina.
        Reservation reservation = lockedReservation(ReservationStatus.CONFIRMED, TODAY.minusDays(daysLate),
                TODAY.plusDays(2), RoomStatus.AVAILABLE);

        // act
        reservationService.checkIn(RESERVATION_ID);

        // assert
        Assertions
            .assertThat(reservation.getStatus())
            .isEqualTo(ReservationStatus.CHECKED_IN);
        Assertions
            .assertThat(reservation
                .getRoom()
                .getStatus())
            .isEqualTo(RoomStatus.OCCUPIED);
        Mockito
            .verify(notifications)
            .checkedIn(reservation);
    }

    @ParameterizedTest(name = "{4}")
    @CsvSource({
        "PENDING, 0, 2, AVAILABLE, reserva pendiente de pago",
        "CANCELLED, 0, 2, AVAILABLE, reserva cancelada",
        "CONFIRMED, -1, 2, AVAILABLE, llegada de mañana",
        "CONFIRMED, 2, 0, AVAILABLE, el día de salida ya no admite entrada",
        "CONFIRMED, 0, 2, CLEANING, habitación en limpieza",
        "CONFIRMED, 0, 2, MAINTENANCE, habitación en mantenimiento",
        "CONFIRMED, 0, 2, OCCUPIED, habitación aún ocupada por el huésped anterior"
    })
    public void ReservationService_checkIn_RejectionLeavesReservationAndRoomUntouched(
        ReservationStatus status,
        int daysSinceArrival,
        int nightsLeft,
        RoomStatus roomStatus,
        String scenario
    ) {
        // arrange
        Reservation reservation = lockedReservation(status, TODAY.minusDays(daysSinceArrival), TODAY.plusDays(nightsLeft),
                roomStatus);

        // act + assert
        Assertions
            .assertThatThrownBy(() -> reservationService.checkIn(RESERVATION_ID))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(error -> Assertions
                .assertThat(((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT));
        // Un rechazo no ocupa la habitación ni cambia el estado de la reserva.
        Assertions
            .assertThat(reservation.getStatus())
            .isEqualTo(status);
        Assertions
            .assertThat(reservation
                .getRoom()
                .getStatus())
            .isEqualTo(roomStatus);
        Mockito
            .verifyNoInteractions(notifications);
    }

    // ---------- U05. Check-out ----------

    @Test
    public void ReservationService_checkOut_OutstandingBalanceKeepsTheGuestCheckedIn() {
        // arrange
        Reservation reservation = lockedReservation(ReservationStatus.CHECKED_IN, TODAY.minusDays(2), TODAY,
                RoomStatus.OCCUPIED);
        Mockito
            .when(billingService.detail(reservation))
            .thenReturn(detailWithBalance("50000"));

        // act + assert
        Assertions
            .assertThatThrownBy(() -> reservationService.checkOut(RESERVATION_ID))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("outstanding balance");
        Assertions
            .assertThat(reservation.getStatus())
            .isEqualTo(ReservationStatus.CHECKED_IN);
        Assertions
            .assertThat(reservation
                .getRoom()
                .getStatus())
            .isEqualTo(RoomStatus.OCCUPIED);
    }

    @ParameterizedTest(name = "habitación {0} queda en {1}")
    @CsvSource({
        "OCCUPIED, CLEANING",
        "MAINTENANCE, MAINTENANCE"
    })
    public void ReservationService_checkOut_SettledStayFreesTheRoomForPreparation(RoomStatus before, RoomStatus after) {
        // arrange
        // Un mantenimiento abierto durante la estancia tiene prioridad sobre la limpieza.
        Reservation reservation = lockedReservation(ReservationStatus.CHECKED_IN, TODAY.minusDays(2), TODAY, before);
        Mockito
            .when(billingService.detail(reservation))
            .thenReturn(detailWithBalance("0"));

        // act
        reservationService.checkOut(RESERVATION_ID);

        // assert
        Assertions
            .assertThat(reservation.getStatus())
            .isEqualTo(ReservationStatus.CHECKED_OUT);
        Assertions
            .assertThat(reservation
                .getRoom()
                .getStatus())
            .isEqualTo(after);
        Mockito
            .verify(notifications)
            .checkedOut(reservation);
    }

    @Test
    public void ReservationService_checkOut_OnlyGuestsInTheHotelCanLeave() {
        // arrange
        lockedReservation(ReservationStatus.CONFIRMED, TODAY, TODAY.plusDays(2), RoomStatus.AVAILABLE);

        // act + assert
        Assertions
            .assertThatThrownBy(() -> reservationService.checkOut(RESERVATION_ID))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("Only checked-in");
    }

    // ---------- Utilidades ----------

    /** Reserva que devuelve el bloqueo de edición, con una habitación del tipo Deluxe. */
    private Reservation lockedReservation(ReservationStatus status, LocalDate checkIn, LocalDate checkOut,
            RoomStatus roomStatus) {
        Room room = Room
            .builder()
                .roomId(301)
                .number(301)
                .floor(3)
                .status(roomStatus)
                .activationStatus(ActivationStatus.ACTIVE)
                .roomType(roomType)
                .build();
        Reservation reservation = Reservation
            .builder()
                .reservationId(RESERVATION_ID)
                .reservationCode("ATL-STAY")
                .client(Client
                    .builder()
                        .clientId(CLIENT_ID)
                        .name("Ana")
                        .lastName("Gómez")
                        .build())
                .room(room)
                .checkInDate(checkIn)
                .checkOutDate(checkOut)
                .guestCount(2)
                .nightlyPrice(new BigDecimal("250000.00"))
                .status(status)
                .build();
        Mockito
            .when(reservationRepository.lockForEditing(RESERVATION_ID))
            .thenReturn(Optional.of(reservation));
        return reservation;
    }

    private static Service service(Integer id, String name) {
        return Service
            .builder()
                .serviceId(id)
                .name(name)
                .price(new BigDecimal("50000.00"))
                .activationStatus(ActivationStatus.ACTIVE)
                .build();
    }

    /** Solo el saldo importa a estas reglas. */
    private static ReservationDetailDTO detailWithBalance(String balance) {
        return new ReservationDetailDTO(null, null, null, null, null, null, 0, null, null, null, null, null, null, null,
                new BigDecimal(balance), List.of(), List.of(), List.of(), null, false, null);
    }
}
