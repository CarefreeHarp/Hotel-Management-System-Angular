package com.example.demo.service.Integration;

import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.dto.response.ReservationDetailDTO.ChargeDTO;
import com.example.demo.dto.response.ReservationDetailDTO.RefundViewDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Operator;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.Service;
import com.example.demo.entities.enums.PaymentStatus;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.AccountingRepository;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.service.BookingService;
import com.example.demo.service.ReservationBillingService;
import com.example.demo.service.RoleService;
import com.example.demo.service.TimeService;
import com.example.demo.service.interfaces.ReservationService;
import com.example.demo.support.HotelFixtures;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * I05, I06 e I07. El dinero de una reserva después de crearla: precios pactados frente a cambios del
 * catálogo, estados y saldos cuando el total sube o baja, y devoluciones repartidas entre efectivo y
 * Wompi. Servicios reales con JPA y H2; cada caso se revierte.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class ReservationBillingTest {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private ReservationBillingService billingService;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private AccountingRepository accountingRepository;

    @Autowired
    private TimeService timeService;

    @Autowired
    private RoleService roleService;

    @PersistenceContext
    private EntityManager entityManager;

    private HotelFixtures fixtures;
    private Client client;
    private Operator operator;
    private RoomType roomType;
    private Room room;
    private Service spa;
    private LocalDate checkIn;

    @BeforeEach
    public void setUp() {
        fixtures = new HotelFixtures(entityManager, roleService, null);
        client = fixtures.client("Ana");
        operator = fixtures.operator("Diego", fixtures.admin("Billing Admin"));
        roomType = fixtures.roomType("Billing", "250000.00", 2);
        room = fixtures.room(roomType, RoomStatus.AVAILABLE);
        spa = fixtures.service("Signature spa", "50000.00");
        checkIn = timeService
            .getCurrentDate()
            .plusDays(10);
        flushAndClear();
    }

    // ---------- I05. Precios pactados ----------

    @Test
    public void ReservationBilling_catalogPriceChanges_KeepTheAgreedPricesAndChargeNewServicesAtToday() {
        // arrange
        // Dos noches a 250.000 con spa a 50.000. Después el hotel sube la tarifa y el spa, y crea la lavandería.
        Integer id = book(client, checkIn, 2, spa);
        entityManager
            .find(RoomType.class, roomType.getRoomTypeId())
            .setNightlyPrice(new BigDecimal("300000.00"));
        entityManager
            .find(Service.class, spa.getServiceId())
            .setPrice(new BigDecimal("80000.00"));
        Service laundry = fixtures.service("Laundry", "30000.00");
        flushAndClear();

        // act
        // Recepción añade la lavandería sin cambiar el tipo ni las fechas.
        staffEdit(id, checkIn, 2, ReservationStatus.PENDING, spa, laundry);
        ReservationDetailDTO detail = details(id);

        // assert
        // Noches y spa conservan el precio aceptado; solo el servicio nuevo usa el precio vigente.
        Assertions
            .assertThat(detail.nightlyPrice())
            .isEqualByComparingTo("250000");
        Assertions
            .assertThat(detail.charges())
            .extracting(ChargeDTO::concept, ChargeDTO::unitPrice)
            .containsExactlyInAnyOrder(
                Assertions.tuple("Signature spa", new BigDecimal("50000.00")),
                Assertions.tuple("Laundry", new BigDecimal("30000.00"))
            );
        Assertions
            .assertThat(detail.total())
            .isEqualByComparingTo("580000");
        // Reserva, folio y detalle muestran el mismo total.
        Reservation stored = reservationRepository
            .findById(id)
            .orElseThrow();
        Assertions
            .assertThat(stored.getTotal())
            .isEqualByComparingTo("580000");
        Assertions
            .assertThat(fixtures
                .folioOf(stored)
                .getTotal())
            .isEqualByComparingTo("580000");
    }

    // ---------- I06. Cambios de total ----------

    @Test
    public void ReservationBilling_paidReservationGetsMoreExpensive_ReturnsToPendingForTheDifference() {
        // arrange
        Integer id = book(client, checkIn, 2);
        reservationService.addOperatorCashPayment(id, operator.getOperatorId(), cash("500000"));
        flushAndClear();
        Assertions
            .assertThat(status(id))
            .isEqualTo(ReservationStatus.CONFIRMED);

        // act
        staffEdit(id, checkIn, 2, ReservationStatus.CONFIRMED, spa);
        ReservationDetailDTO detail = details(id);

        // assert
        // Lo pagado ya no cubre el total: la reserva vuelve a pendiente por los 50.000 del spa, sin devoluciones.
        Assertions
            .assertThat(detail
                .reservation()
                .getStatus())
            .isEqualTo(ReservationStatus.PENDING);
        Assertions
            .assertThat(detail.balance())
            .isEqualByComparingTo("50000");
        Assertions
            .assertThat(detail.refunds())
            .isEmpty();
    }

    @Test
    public void ReservationBilling_guestInHouseAddsAService_StaysCheckedInWithTheNewBalance() {
        // arrange
        // Huésped alojado que ya pagó sus dos noches.
        LocalDate today = timeService.getCurrentDate();
        Reservation stay = fixtures.stay(client, room, today.minusDays(1), today.plusDays(1),
                ReservationStatus.CHECKED_IN);
        fixtures.payment(fixtures.folioOf(stay), "500000.00", "CASH", PaymentStatus.APPROVED, today.atTime(8, 0));
        flushAndClear();

        // act
        staffEdit(stay.getReservationId(), stay.getCheckInDate(), 2, ReservationStatus.CHECKED_IN, spa);
        ReservationDetailDTO detail = details(stay.getReservationId());

        // assert
        // Sigue alojado: el nuevo saldo se cobra antes del check-out.
        Assertions
            .assertThat(detail
                .reservation()
                .getStatus())
            .isEqualTo(ReservationStatus.CHECKED_IN);
        Assertions
            .assertThat(detail.balance())
            .isEqualByComparingTo("50000");
    }

    @Test
    public void ReservationBilling_totalLoweredToWhatWasPaid_ConfirmsWithoutRefund() {
        // arrange
        // Dos noches con spa (550.000) y un abono de 300.000: queda pendiente.
        Integer id = book(client, checkIn, 2, spa);
        reservationService.addOperatorCashPayment(id, operator.getOperatorId(), cash("300000"));
        flushAndClear();

        // act
        // Una sola noche con spa cuesta exactamente lo pagado.
        staffEdit(id, checkIn, 1, ReservationStatus.PENDING, spa);
        ReservationDetailDTO detail = details(id);

        // assert
        Assertions
            .assertThat(detail
                .reservation()
                .getStatus())
            .isEqualTo(ReservationStatus.CONFIRMED);
        Assertions
            .assertThat(detail.folioStatus())
            .isEqualTo("PAID");
        Assertions
            .assertThat(detail.balance())
            .isEqualByComparingTo("0");
        Assertions
            .assertThat(detail.refunds())
            .isEmpty();
    }

    @Test
    public void ReservationBilling_totalLoweredBelowWhatWasPaid_RefundsTheDifferenceForModification() {
        // arrange
        Integer id = book(client, checkIn, 2, spa);
        reservationService.addOperatorCashPayment(id, operator.getOperatorId(), cash("300000"));
        flushAndClear();

        // act
        // Una noche sin spa: 250.000. Sobran 50.000 de lo pagado.
        staffEdit(id, checkIn, 1, ReservationStatus.PENDING);
        ReservationDetailDTO detail = details(id);

        // assert
        Assertions
            .assertThat(detail.refunds())
            .singleElement()
            .satisfies(refund -> {
                Assertions
                    .assertThat(refund.amount())
                    .isEqualByComparingTo("50000");
                Assertions
                    .assertThat(refund.reason())
                    .isEqualTo("MODIFICATION");
                Assertions
                    .assertThat(refund.refundMethod())
                    .isEqualTo("CASH");
            });
        Assertions
            .assertThat(detail
                .reservation()
                .getStatus())
            .isEqualTo(ReservationStatus.CONFIRMED);
        Assertions
            .assertThat(detail.balance())
            .isEqualByComparingTo("0");
        Assertions
            .assertThat(detail.paidTotal())
            .isEqualByComparingTo("250000");
    }

    // ---------- I07. Devoluciones mixtas ----------

    @Test
    public void ReservationBilling_mixedPayments_RecordsApprovedRefundsForAccountingWithoutDuplicates() {
        // arrange
        // 500.000 pagados: 200.000 en efectivo en recepción y 300.000 con Wompi.
        Integer id = book(client, checkIn, 2);
        reservationService.addOperatorCashPayment(id, operator.getOperatorId(), cash("200000"));
        billingService.addVerifiedWompiPayment(reservationRepository
            .findById(id)
            .orElseThrow(), new BigDecimal("300000.00"), "wompi-tx-500");
        flushAndClear();

        // act
        // El total baja a una noche (250.000) y después el cliente cancela. La cancelación se repite.
        staffEdit(id, checkIn, 1, ReservationStatus.CONFIRMED);
        flushAndClear();
        ReservationDetailDTO modified = details(id);
        reservationService.cancelReservation(id, false);
        flushAndClear();
        reservationService.cancelReservation(id, false);
        flushAndClear();
        ReservationDetailDTO cancelled = details(id);

        // assert
        // La rebaja registra 200.000 de efectivo y 50.000 del cobro de Wompi como ajustes aprobados.
        Assertions
            .assertThat(modified.refunds())
            .extracting(RefundViewDTO::refundMethod, RefundViewDTO::status, RefundViewDTO::reason)
            .containsExactlyInAnyOrder(
                Assertions.tuple("CASH", "APPROVED", "MODIFICATION"),
                Assertions.tuple("WOMPI", "APPROVED", "MODIFICATION")
            );
        Assertions
            .assertThat(modified.balance())
            .isEqualByComparingTo("0");
        // Cancelación: solo lo que quedaba del cobro de Wompi. Repetirla no crea otra devolución.
        Assertions
            .assertThat(cancelled.refunds())
            .hasSize(3)
            .filteredOn(refund -> "CANCELLATION".equals(refund.reason()))
            .singleElement()
            .satisfies(refund -> {
                Assertions
                    .assertThat(refund.amount())
                    .isEqualByComparingTo("250000");
                Assertions
                    .assertThat(refund.refundMethod())
                    .isEqualTo("WOMPI");
                Assertions
                    .assertThat(refund.status())
                    .isEqualTo("APPROVED");
            });
        BigDecimal refunded = cancelled
            .refunds()
            .stream()
            .map(RefundViewDTO::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        Assertions
            .assertThat(refunded)
            .isEqualByComparingTo("500000");
        // Contabilidad incluye ambos ajustes en el día en que se registraron, aunque la estancia sea futura.
        LocalDate refundDate = timeService.getCurrentDate();
        BigDecimal accountingRefunds = accountingRepository.sumApprovedRefunds(
            refundDate.atStartOfDay(),
            refundDate
                .plusDays(1)
                .atStartOfDay()
        );
        Assertions
            .assertThat(accountingRefunds)
            .isEqualByComparingTo("500000");
        // Los cobros originales se conservan intactos y la reserva no pide más dinero.
        Assertions
            .assertThat(cancelled.payments())
            .hasSize(2)
            .allSatisfy(payment -> Assertions
                .assertThat(payment.status())
                .isEqualTo("APPROVED"));
        Assertions
            .assertThat(cancelled.balance())
            .isEqualByComparingTo("0");
        Assertions
            .assertThat(cancelled.folioStatus())
            .isEqualTo("CANCELLED");
    }

    @Test
    public void ReservationBilling_cancelWithoutPayments_CreatesNoRefund() {
        // arrange
        Integer id = book(client, checkIn, 2);

        // act
        reservationService.cancelReservation(id, false);
        flushAndClear();

        // assert
        // Nada pagado, nada que devolver: no deben aparecer devoluciones de importe cero.
        Assertions
            .assertThat(details(id).refunds())
            .isEmpty();
        Assertions
            .assertThat(status(id))
            .isEqualTo(ReservationStatus.CANCELLED);
    }

    // ---------- Utilidades ----------

    /** Reserva del cliente con el flujo real: pendiente de pago y con su folio. */
    private Integer book(Client owner, LocalDate arrival, int nights, Service... services) {
        List<Service> selected = new ArrayList<>();
        for (Service service : services) {
            selected.add(Service
                .builder()
                    .serviceId(service.getServiceId())
                    .build());
        }
        Reservation input = Reservation
            .builder()
                .client(Client
                    .builder()
                        .clientId(owner.getClientId())
                        .build())
                .room(Room
                    .builder()
                        .roomType(RoomType
                            .builder()
                                .roomTypeId(roomType.getRoomTypeId())
                                .build())
                        .build())
                .checkInDate(arrival)
                .checkOutDate(arrival.plusDays(nights))
                .guestCount(2)
                .services(selected)
                .build();
        Integer id = bookingService
            .createReservation(input)
            .reservation()
            .getReservationId();
        flushAndClear();
        return id;
    }

    /** Edición del personal: mismo tipo, la llegada indicada, las noches, el estado y los servicios elegidos. */
    private void staffEdit(Integer id, LocalDate arrival, int nights, ReservationStatus status, Service... services) {
        List<Service> selected = new ArrayList<>();
        for (Service service : services) {
            selected.add(Service
                .builder()
                    .serviceId(service.getServiceId())
                    .build());
        }
        reservationService.updateReservation(id, Reservation
            .builder()
                .room(Room
                    .builder()
                        .roomType(RoomType
                            .builder()
                                .roomTypeId(roomType.getRoomTypeId())
                                .build())
                        .build())
                .checkInDate(arrival)
                .checkOutDate(arrival.plusDays(nights))
                .guestCount(2)
                .status(status)
                .services(selected)
                .build());
        flushAndClear();
    }

    private static Payment cash(String amount) {
        return Payment
            .builder()
                .amount(new BigDecimal(amount))
                .build();
    }

    private ReservationDetailDTO details(Integer id) {
        return reservationService.readReservationDetails(id);
    }

    private ReservationStatus status(Integer id) {
        return reservationRepository
            .findById(id)
            .orElseThrow()
            .getStatus();
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
