package com.example.demo.service.Integration;

import com.example.demo.dto.response.NotificationDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.entities.enums.NotificationType;
import com.example.demo.entities.enums.PaymentStatus;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.service.DailyNotificationService;
import com.example.demo.service.NotificationService;
import com.example.demo.service.RoleService;
import com.example.demo.service.TimeService;
import com.example.demo.service.interfaces.FrontDeskService;
import com.example.demo.service.interfaces.ReservationService;
import com.example.demo.support.HotelFixtures;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * I17. Las inasistencias que se cierran a medianoche: una sola vez, sin reembolso y con un solo aviso.
 * Los datos se preparan alrededor de la fecha actual del hotel y cada caso se revierte al terminar.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class DailyOperationsTest {

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private FrontDeskService frontDeskService;

    @Autowired
    private DailyNotificationService dailyNotifications;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private TimeService timeService;

    @Autowired
    private RoleService roleService;

    @PersistenceContext
    private EntityManager entityManager;

    private HotelFixtures fixtures;
    private RoomType roomType;
    private LocalDate today;

    @BeforeEach
    public void setUp() {
        fixtures = new HotelFixtures(entityManager, roleService, null);
        roomType = fixtures.roomType("Daily", "250000.00", 2);
        today = timeService.getCurrentDate();
    }

    // ---------- I17. Inasistencias ----------

    @Test
    public void NoShows_stayEndsWithoutCheckIn_ClosesPendingAndConfirmedOnlyOnce() {
        // arrange
        // Todas salen hoy. Solo la pendiente y la confirmada (con un abono) nunca hicieron check-in.
        Client pendingGuest = fixtures.client("Paula");
        Client paidGuest = fixtures.client("Carlos");
        Room room = fixtures.room(roomType, RoomStatus.AVAILABLE);
        Reservation pending = fixtures.stay(pendingGuest, room, today.minusDays(2), today, ReservationStatus.PENDING);
        Reservation confirmed = fixtures.stay(paidGuest, room, today.minusDays(2), today, ReservationStatus.CONFIRMED);
        fixtures.payment(fixtures.folioOf(confirmed), "500000.00", "CASH", PaymentStatus.APPROVED,
                today.minusDays(5).atTime(9, 0));
        Reservation inHouse = fixtures.stay(fixtures.client("Hugo"), room, today.minusDays(2), today,
                ReservationStatus.CHECKED_IN);
        Reservation cancelled = fixtures.stay(fixtures.client("Ines"), room, today.minusDays(2), today,
                ReservationStatus.CANCELLED);
        Reservation leavesTomorrow = fixtures.stay(fixtures.client("Fabio"), room, today.minusDays(1), today.plusDays(1),
                ReservationStatus.CONFIRMED);
        flushAndClear();

        // act
        // La medianoche se procesa y, por un reintento, se repite.
        reservationService.markNoShows(today);
        flushAndClear();
        int repeated = reservationService.markNoShows(today);
        flushAndClear();

        // assert
        Assertions
            .assertThat(status(pending))
            .isEqualTo(ReservationStatus.NO_SHOW);
        Assertions
            .assertThat(status(confirmed))
            .isEqualTo(ReservationStatus.NO_SHOW);
        Assertions
            .assertThat(status(inHouse))
            .isEqualTo(ReservationStatus.CHECKED_IN);
        Assertions
            .assertThat(status(cancelled))
            .isEqualTo(ReservationStatus.CANCELLED);
        Assertions
            .assertThat(status(leavesTomorrow))
            .isEqualTo(ReservationStatus.CONFIRMED);
        Assertions
            .assertThat(repeated)
            .isZero();
        // La inasistencia no devuelve dinero: el abono sigue registrado y no aparece ninguna devolución.
        var paidDetail = reservationService.readReservationDetails(confirmed.getReservationId());
        Assertions
            .assertThat(paidDetail.payments())
            .hasSize(1);
        Assertions
            .assertThat(paidDetail.refunds())
            .isEmpty();
        // Cada cliente recibe un solo aviso aunque la medianoche se haya procesado dos veces.
        Assertions
            .assertThat(clientNotices(pendingGuest, NotificationType.RESERVATION_NO_SHOW))
            .hasSize(1);
        Assertions
            .assertThat(clientNotices(paidGuest, NotificationType.RESERVATION_NO_SHOW))
            .hasSize(1);
    }

    // ---------- Utilidades ----------

    private ReservationStatus status(Reservation reservation) {
        return reservationRepository
            .findById(reservation.getReservationId())
            .orElseThrow()
            .getStatus();
    }

    private List<NotificationDTO> clientNotices(Client client, NotificationType type) {
        return notificationService
            .feed(client
                .getUser()
                .getId(), NotificationAudience.CLIENT)
            .notifications()
            .stream()
            .filter(notice -> notice.type() == type)
            .toList();
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
