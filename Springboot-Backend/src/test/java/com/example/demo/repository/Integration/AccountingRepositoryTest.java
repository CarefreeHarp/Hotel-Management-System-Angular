/*
 * 2. Ejecuta en PowerShell:
 *    .\mvnw.cmd "-Dtest=AccountingRepositoryTest" test
 * El resumen también queda en:
 * target/surefire-reports/com.example.demo.repository.Integration.AccountingRepositoryTest.txt
 */
package com.example.demo.repository.Integration;

import com.example.demo.entities.Folio;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Refund;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.enums.FolioConcept;
import com.example.demo.entities.enums.FolioStatus;
import com.example.demo.entities.enums.PaymentStatus;
import com.example.demo.entities.enums.RefundReason;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.AccountingRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Ejecuta cinco consultas SQL nativas contra H2; cada prueba revierte sus
 * datos. Usa la base temporal del perfil test, sin modificar la base de la aplicación.
 * Cada assertThat compara el resultado real de la consulta con el valor esperado.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase
    .Replace
    .NONE)
class AccountingRepositoryTest {
    // Se incluyen reservas creadas desde FROM, pero se excluyen las creadas en UNTIL.
    private static final LocalDateTime FROM = LocalDateTime.of(2026, 1, 15, 0, 0);
    private static final LocalDateTime UNTIL = LocalDateTime.of(2026, 3, 1, 0, 0);

    @Autowired
    private AccountingRepository repository;
    @Autowired
    private TestEntityManager entityManager;
    private int sequence;

    /**
     * Comprueba el saldo actual de las reservas creadas en el período.
     * Usa el total final guardado (800), sin volver a aplicar el descuento.
     * Solo resta pagos aprobados y suma reembolsos aprobados, aunque sus fechas
     * estén fuera del período. Los varios movimientos no deben duplicar las sumas.
     * Una reserva con pago de más aporta cero; una No-Show mantiene su deuda (70).
     * Excluye canceladas y reservas fuera del período. Espera 550 + 0 + 70 = 620.
     * Primero verifica que, sin reservas, el saldo sea cero.
     */
    @Test
    void sumOutstandingBalances_UsesHistoricalTotalAndApprovedMovementsWithoutMultiplyingRows() {
        assertThat(repository.sumOutstandingBalances(FROM, UNTIL)).isEqualByComparingTo("0");
        Reservation discounted = reservation(FROM, ReservationStatus.CONFIRMED, 2, 2, "800", null);
        discounted.setDiscountApplied(true);
        Folio folio = folio(discounted);
        // Todos los movimientos cuentan, incluso fuera del periodo de creacion de la
        // reserva.
        payment(folio, "200", PaymentStatus.APPROVED, FROM.minusDays(1));
        payment(folio, "100", PaymentStatus.APPROVED, UNTIL.plusDays(1));
        payment(folio, "900", PaymentStatus.REJECTED, FROM);
        payment(folio, "900", PaymentStatus.PENDING, FROM);
        refund(folio, "40", PaymentStatus.APPROVED);
        refund(folio, "10", PaymentStatus.APPROVED);
        refund(folio, "900", PaymentStatus.REJECTED);
        refund(folio, "900", PaymentStatus.PENDING);
        Reservation overpaid = reservation(FROM, ReservationStatus.PENDING, 1, 1, "100", null);
        payment(folio(overpaid), "200", PaymentStatus.APPROVED, FROM);
        reservation(FROM, ReservationStatus.NO_SHOW, 1, 1, "70", null);
        reservation(FROM, ReservationStatus.CANCELLED, 1, 1, "9000", null);
        reservation(FROM.minusSeconds(1), ReservationStatus.PENDING, 1, 1, "9000", null);
        reservation(UNTIL, ReservationStatus.PENDING, 1, 1, "9000", null);
        flushAndClear();

        // 800 - (200 + 100) + (40 + 10) + max(100 - 200, 0) + 70.
        assertThat(repository.sumOutstandingBalances(FROM, UNTIL)).isEqualByComparingTo("620");
    }

    /**
     * Comprueba el conteo por estado: dos pendientes, una confirmada y una con
     * check-in. Las canceladas, finalizadas y No-Show no deben aparecer.
     * Incluye la fecha inicial y excluye registros anteriores y la fecha final.
     * También verifica el orden alfabético de los estados y que, sin datos,
     * se devuelva una lista vacía.
     */
    @Test
    void countReservationsByStatus_FiltersActiveStatusesAndCreationBoundaries() {
        assertThat(repository.countReservationsByStatus(FROM, UNTIL)).isEmpty();
        reservation(FROM, ReservationStatus.PENDING, 1, 1, "100", null);
        reservation(FROM.plusDays(1), ReservationStatus.PENDING, 1, 1, "100", null);
        reservation(FROM, ReservationStatus.CONFIRMED, 1, 1, "100", null);
        reservation(FROM, ReservationStatus.CHECKED_IN, 1, 1, "100", null);
        for (ReservationStatus status : new ReservationStatus[] {
                ReservationStatus.CANCELLED, ReservationStatus.CHECKED_OUT, ReservationStatus.NO_SHOW }) {
            reservation(FROM, status, 1, 1, "100", null);
        }
        reservation(FROM.minusSeconds(1), ReservationStatus.PENDING, 1, 1, "100", null);
        reservation(UNTIL, ReservationStatus.CONFIRMED, 1, 1, "100", null);
        flushAndClear();

        assertThat(repository.countReservationsByStatus(FROM, UNTIL))
                .extracting(AccountingRepository.StatusRow::getStatus, AccountingRepository.StatusRow::getReservations)
                .containsExactly(tuple("CHECKED_IN", 1L), tuple("CONFIRMED", 1L), tuple("PENDING", 2L));
    }

    /**
     * Comprueba la agrupación por mes de creación: dos reservas en enero y dos
     * en febrero, incluidas canceladas y No-Show. El mes se representa con su
     * primer día, aunque el filtro empiece el 15 de enero.
     * Excluye registros fuera del período y comprueba el orden cronológico.
     * Sin reservas debe devolver una lista vacía.
     */
    @Test
    void countReservationTrend_GroupsCalendarMonthsIncludingCancelledReservations() {
        assertThat(repository.countReservationTrend(FROM, UNTIL)).isEmpty();
        reservation(FROM, ReservationStatus.PENDING, 1, 1, "100", null);
        reservation(FROM.plusDays(1), ReservationStatus.CANCELLED, 1, 1, "100", null);
        reservation(LocalDateTime.of(2026, 2, 1, 0, 0), ReservationStatus.CONFIRMED, 1, 1, "100", null);
        reservation(UNTIL.minusSeconds(1), ReservationStatus.NO_SHOW, 1, 1, "100", null);
        reservation(FROM.minusSeconds(1), ReservationStatus.PENDING, 1, 1, "100", null);
        reservation(UNTIL, ReservationStatus.PENDING, 1, 1, "100", null);
        flushAndClear();

        assertThat(repository.countReservationTrend(FROM, UNTIL))
                .extracting(AccountingRepository.TrendRow::getBucket, AccountingRepository.TrendRow::getReservations)
                .containsExactly(tuple(LocalDate.of(2026, 1, 1), 2L), tuple(LocalDate.of(2026, 2, 1), 2L));
    }

    /**
     * Comprueba el ranking: Suite tiene dos reservas y siete noches; Deluxe,
     * una reserva y dos noches; el grupo sin habitación, una y cinco noches.
     * Suma todas las noches contratadas, aunque la estancia esté fuera del período.
     * Incluye No-Show y excluye canceladas y reservas creadas fuera del filtro.
     * Ordena por cantidad descendente y, en empates, por nombre ascendente.
     * Sin reservas debe devolver una lista vacía.
     */
    @Test
    void rankRoomTypes_CountsFullStaysAndUnassignedRoomsWithDeterministicOrder() {
        assertThat(repository.rankRoomTypes(FROM, UNTIL)).isEmpty();
        Room suite = room("Suite", 101);
        Room deluxe = room("Deluxe", 102);
        reservation(FROM, ReservationStatus.CONFIRMED, 3, 2, "100", suite);
        reservation(FROM, ReservationStatus.NO_SHOW, 4, 2, "100", suite);
        reservation(FROM, ReservationStatus.PENDING, 2, 1, "100", deluxe);
        reservation(FROM, ReservationStatus.PENDING, 5, 1, "100", null);
        reservation(FROM, ReservationStatus.CANCELLED, 20, 1, "100", deluxe);
        reservation(FROM.minusSeconds(1), ReservationStatus.PENDING, 20, 1, "100", deluxe);
        reservation(UNTIL, ReservationStatus.PENDING, 20, 1, "100", deluxe);
        flushAndClear();

        assertThat(repository.rankRoomTypes(FROM, UNTIL))
                .extracting(AccountingRepository.RoomRow::getName, AccountingRepository.RoomRow::getReservations,
                        AccountingRepository.RoomRow::getNights)
                .containsExactly(tuple("Suite", 2L, 7L), tuple("Deluxe", 1L, 2L),
                        tuple("Unassigned room type", 1L, 5L));
    }

    /**
     * Comprueba los promedios de dos reservas: (2 + 5) / 2 = 3,5 noches
     * y (1 + 4) / 2 = 2,5 huéspedes. Así detecta si se pierden los decimales.
     * Incluye No-Show, pero excluye canceladas y reservas fuera del período.
     * Sin datos ambos promedios deben ser cero, en lugar de null.
     */
    @Test
    void summarizeStays_ReturnsZeroWhenEmptyAndFractionalAveragesForNonCancelledCohort() {
        AccountingRepository.StayRow empty = repository.summarizeStays(FROM, UNTIL);
        assertThat(empty.getAverageNights()).isZero();
        assertThat(empty.getAverageGuests()).isZero();
        reservation(FROM, ReservationStatus.CONFIRMED, 2, 1, "100", null);
        reservation(UNTIL.minusSeconds(1), ReservationStatus.NO_SHOW, 5, 4, "100", null);
        reservation(FROM, ReservationStatus.CANCELLED, 30, 8, "100", null);
        reservation(FROM.minusSeconds(1), ReservationStatus.PENDING, 30, 8, "100", null);
        reservation(UNTIL, ReservationStatus.PENDING, 30, 8, "100", null);
        flushAndClear();

        AccountingRepository.StayRow result = repository.summarizeStays(FROM, UNTIL);
        assertThat(result.getAverageNights()).isEqualTo(3.5);
        assertThat(result.getAverageGuests()).isEqualTo(2.5);
    }

    private Reservation reservation(LocalDateTime createdAt, ReservationStatus status,
            int nights, int guests, String total, Room room) {
        // La estancia queda fuera del periodo: las consultas deben filtrar por
        // creacion.
        LocalDate checkIn = LocalDate.of(2026, 4, 1);
        return entityManager.persist(Reservation
            .builder()
                .reservationCode("ACC-" + ++sequence)
            .createdAt(createdAt)
            .status(status)
                .checkInDate(checkIn)
            .checkOutDate(checkIn.plusDays(nights))
            .guestCount(guests)
                .nightlyPrice(new BigDecimal("100"))
            .total(new BigDecimal(total))
            .room(room)
            .build());
    }

    private Room room(String name, int number) {
        RoomType type = entityManager.persist(RoomType
            .builder()
            .name(name)
            .description("Test room type")
                .nightlyPrice(new BigDecimal("100"))
            .maxCapacity(4)
            .mainPhoto("https://example.com/room.jpg")
            .build());
        return entityManager.persist(Room
            .builder()
            .number(number)
            .floor(1)
            .status(RoomStatus.AVAILABLE)
                .roomType(type)
            .build());
    }

    private Folio folio(Reservation reservation) {
        return entityManager.persist(Folio
            .builder()
            .reservation(reservation)
            .concept(FolioConcept.RESERVATION)
                .total(reservation.getTotal())
            .status(FolioStatus.PENDING)
            .issuedAt(FROM)
            .build());
    }

    private void payment(Folio folio, String amount, PaymentStatus status, LocalDateTime paidAt) {
        entityManager.persist(Payment
            .builder()
            .folio(folio)
            .amount(new BigDecimal(amount))
                .paymentMethod("CARD")
            .status(status)
            .paidAt(paidAt)
            .build());
    }

    private void refund(Folio folio, String amount, PaymentStatus status) {
        entityManager.persist(Refund
            .builder()
            .folio(folio)
            .amount(new BigDecimal(amount))
            .refundMethod("CARD")
                .reason(RefundReason.MODIFICATION)
            .status(status)
            .refundedAt(UNTIL.plusDays(1))
            .build());
    }

    private void flushAndClear() {
        // Envía los cambios pendientes a H2 y limpia la caché de entidades de JPA.
        // Las consultas posteriores comprueban los datos guardados en la base.
        entityManager.flush();
        entityManager.clear();
    }
}
