package com.example.demo.service.Integration;

import com.example.demo.dto.response.AccountingDashboardDTO;
import com.example.demo.dto.response.AccountingDashboardDTO.FinancialSummaryDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Folio;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.Subscription;
import com.example.demo.entities.enums.FolioStatus;
import com.example.demo.entities.enums.PaymentStatus;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.entities.enums.SubscriptionStatus;
import com.example.demo.service.RoleService;
import com.example.demo.service.interfaces.AccountingService;
import com.example.demo.support.HotelFixtures;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * I19. El cierre de caja de un mes con datos conocidos. Cuenta lo cobrado por la fecha del movimiento,
 * no por la de la reserva; separa reservas y AtlanPlus+; deja fuera intentos rechazados, devoluciones
 * pendientes y movimientos fuera del intervalo, incluido uno justo a la medianoche siguiente al cierre.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class AccountingReconciliationTest {

    private static final LocalDate FROM = LocalDate.of(2026, 3, 1);
    private static final LocalDate TO = LocalDate.of(2026, 3, 31);

    @Autowired
    private AccountingService accountingService;

    @Autowired
    private RoleService roleService;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    public void Accounting_monthClose_CountsMovementsByTheirOwnDate() {
        // arrange
        HotelFixtures fixtures = new HotelFixtures(entityManager, roleService, null);
        Client guest = fixtures.client("Marta");
        Room room = fixtures.room(fixtures.roomType("Accounting", "300000.00", 2), RoomStatus.AVAILABLE);
        // La reserva se creó en febrero, pero su abono entró en marzo: cuenta en marzo.
        Reservation stay = fixtures.stay(guest, room, LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 3),
                ReservationStatus.CHECKED_OUT);
        Folio folio = fixtures.folioOf(stay);
        fixtures.payment(folio, "300000.00", "CASH", PaymentStatus.APPROVED, at(2026, 3, 5, 10, 0));
        // Un intento rechazado y una devolución que Wompi aún no confirma no mueven dinero.
        fixtures.payment(folio, "120000.00", "WOMPI", PaymentStatus.REJECTED, at(2026, 3, 6, 11, 0));
        fixtures.refund(folio, "80000.00", "CASH", PaymentStatus.APPROVED, at(2026, 3, 10, 12, 0));
        fixtures.refund(folio, "20000.00", "WOMPI", PaymentStatus.PENDING, at(2026, 3, 11, 12, 0));
        // Fuera del intervalo: un minuto antes del inicio y justo la medianoche siguiente al último día.
        fixtures.payment(folio, "50000.00", "CASH", PaymentStatus.APPROVED, at(2026, 2, 28, 23, 59));
        fixtures.payment(folio, "999000.00", "CASH", PaymentStatus.APPROVED, at(2026, 4, 1, 0, 0));
        // Mensualidad de AtlanPlus+ cobrada en marzo.
        Client member = fixtures.client("Socio");
        Subscription plan = fixtures.subscription(member, LocalDate.of(2026, 4, 14), SubscriptionStatus.UP_TO_DATE);
        Folio monthly = fixtures.subscriptionFolio(member, plan, LocalDate.of(2026, 3, 15), FolioStatus.PAID);
        fixtures.payment(monthly, "1000000.00", "WOMPI", PaymentStatus.APPROVED, at(2026, 3, 15, 0, 0));
        entityManager.flush();
        entityManager.clear();

        // act
        AccountingDashboardDTO dashboard = accountingService.readAccountingDashboard(FROM, TO);

        // assert
        // Cobrado 1.300.000 (300.000 de reservas y 1.000.000 del plan), devuelto 80.000 y neto 1.220.000.
        FinancialSummaryDTO money = dashboard.financial();
        Assertions
            .assertThat(money.payments())
            .isEqualByComparingTo("1300000");
        Assertions
            .assertThat(money.reservationPayments())
            .isEqualByComparingTo("300000");
        Assertions
            .assertThat(money.subscriptionPayments())
            .isEqualByComparingTo("1000000");
        Assertions
            .assertThat(money.refunds())
            .isEqualByComparingTo("80000");
        Assertions
            .assertThat(money.netCollected())
            .isEqualByComparingTo("1220000");
    }

    @Test
    public void Accounting_monthWithoutMovements_ShowsZeroInsteadOfEmpty() {
        // act
        // Un mes de 2019, anterior a cualquier dato: el tablero debe mostrar ceros, no fallar.
        FinancialSummaryDTO money = accountingService
            .readAccountingDashboard(LocalDate.of(2019, 1, 1), LocalDate.of(2019, 1, 31))
            .financial();

        // assert
        Assertions
            .assertThat(money.payments())
            .isEqualByComparingTo("0");
        Assertions
            .assertThat(money.refunds())
            .isEqualByComparingTo("0");
        Assertions
            .assertThat(money.netCollected())
            .isEqualByComparingTo("0");
    }

    private static LocalDateTime at(int year, int month, int day, int hour, int minute) {
        return LocalDateTime.of(year, month, day, hour, minute);
    }
}
