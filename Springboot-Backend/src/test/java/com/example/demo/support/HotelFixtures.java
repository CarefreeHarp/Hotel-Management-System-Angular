package com.example.demo.support;

import com.example.demo.entities.Administrator;
import com.example.demo.entities.Client;
import com.example.demo.entities.Folio;
import com.example.demo.entities.FolioItem;
import com.example.demo.entities.Operator;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Refund;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.Service;
import com.example.demo.entities.Subscription;
import com.example.demo.entities.Worker;
import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.entities.enums.FolioConcept;
import com.example.demo.entities.enums.FolioStatus;
import com.example.demo.entities.enums.PaymentStatus;
import com.example.demo.entities.enums.RefundReason;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.entities.enums.SubscriptionStatus;
import com.example.demo.entities.enums.WorkerType;
import com.example.demo.service.RoleService;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Datos de prueba del hotel para las suites de integración. Persiste con el EntityManager recibido, así que
 * participa en la transacción de quien lo llama: se revierte con la prueba o se confirma dentro de un
 * TransactionTemplate. Los correos, documentos, números de habitación y códigos se numeran para no repetirse
 * entre pruebas que comparten la misma base.
 */
public class HotelFixtures {
    // Contraseña de todas las cuentas de prueba. Solo se codifica cuando la prueba inicia sesión de verdad.
    public static final String PASSWORD = "Fixture2026!";
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    private final EntityManager entityManager;
    private final RoleService roles;
    private final PasswordEncoder passwords;

    public HotelFixtures(EntityManager entityManager, RoleService roles, PasswordEncoder passwords) {
        this.entityManager = entityManager;
        this.roles = roles;
        this.passwords = passwords;
    }

    public static int next() {
        return SEQUENCE.incrementAndGet();
    }

    // ---------- Cuentas ----------

    /** Cliente con correo confirmado y rol CLIENT. */
    public Client client(String name) {
        int number = next();
        String email = name.toLowerCase() + "." + number + "@fixture.test";
        String password = encoded();
        Client client = Client
            .builder()
                .name(name)
                .lastName("Fixture")
                .nationalId(String.valueOf(1_500_000_000L + number))
                .phone("3000000000")
                .email(email)
                .password(password)
                .countryCode("CO")
                .emailVerified(true)
                .user(roles.createUser(email, password, "CLIENT"))
                .build();
        entityManager.persist(client);
        return client;
    }

    public Administrator admin(String name) {
        String email = name.toLowerCase().replace(' ', '.') + "." + next() + "@fixture.test";
        String password = encoded();
        Administrator admin = Administrator
            .builder()
                .name(name)
                .email(email)
                .password(password)
                .user(roles.createUser(email, password, "ADMIN"))
                .build();
        entityManager.persist(admin);
        return admin;
    }

    public Operator operator(String name, Administrator admin) {
        String email = name.toLowerCase() + "." + next() + "@fixture.test";
        String password = encoded();
        Operator operator = Operator
            .builder()
                .name(name)
                .lastName("Fixture")
                .email(email)
                .password(password)
                .admin(admin)
                .user(roles.createUser(email, password, "OPERATOR"))
                .build();
        entityManager.persist(operator);
        return operator;
    }

    public Worker worker(String name, WorkerType type) {
        String email = name.toLowerCase() + "." + next() + "@fixture.test";
        String password = encoded();
        Worker worker = Worker
            .builder()
                .name(name)
                .lastName("Fixture")
                .email(email)
                .password(password)
                .type(type)
                .user(roles.createUser(email, password, type.name()))
                .build();
        entityManager.persist(worker);
        return worker;
    }

    // ---------- Inventario ----------

    public RoomType roomType(String name, String nightlyPrice, int capacity) {
        RoomType type = RoomType
            .builder()
                .name(name + " " + next())
                .description("Room type for automated tests")
                .nightlyPrice(new BigDecimal(nightlyPrice))
                .maxCapacity(capacity)
                .mainPhoto("https://example.com/room.jpg")
                .build();
        entityManager.persist(type);
        return type;
    }

    public Room room(RoomType type, RoomStatus status) {
        Room room = Room
            .builder()
                .number(7000 + next())
                .floor(7)
                .status(status)
                .roomType(type)
                .activationStatus(ActivationStatus.ACTIVE)
                .build();
        entityManager.persist(room);
        return room;
    }

    public Service service(String name, String price) {
        int number = next();
        Service service = Service
            .builder()
                .name(name)
                .urlName("fixture-service-" + number)
                .description("Service for automated tests")
                .price(new BigDecimal(price))
                .category("Wellness")
                .mainImageUrl("https://example.com/service.jpg")
                .build();
        entityManager.persist(service);
        return service;
    }

    // ---------- Estancias y dinero ----------

    /**
     * Reserva con su folio de reserva y un cargo por servicio, igual que los crea BookingService. Permite
     * fechas pasadas o de hoy, que el flujo de reserva rechaza, para preparar llegadas, alojados y salidas.
     */
    public Reservation stay(Client client, Room room, LocalDate checkIn, LocalDate checkOut,
            ReservationStatus status, Service... services) {
        LocalDateTime createdAt = checkIn
            .minusDays(20)
            .atTime(9, 0);
        List<Service> contracted = new ArrayList<>(List.of(services));
        Reservation reservation = Reservation
            .builder()
                .reservationCode("FIX-" + next())
                .client(client)
                .room(room)
                .checkInDate(checkIn)
                .checkOutDate(checkOut)
                .guestCount(1)
                .nightlyPrice(room
                    .getRoomType()
                    .getNightlyPrice())
                .status(status)
                .createdAt(createdAt)
                .services(contracted)
                .build();
        entityManager.persist(reservation);
        Folio folio = Folio
            .builder()
                .reservation(reservation)
                .concept(FolioConcept.RESERVATION)
                .total(reservation.getTotal())
                .issuedAt(createdAt)
                .status(status == ReservationStatus.CANCELLED ? FolioStatus.CANCELLED : FolioStatus.PENDING)
                .build();
        entityManager.persist(folio);
        for (Service service : contracted) {
            entityManager.persist(FolioItem
                .builder()
                    .folio(folio)
                    .service(service)
                    .concept(service.getName())
                    .unitPrice(service.getPrice())
                    .quantity(1)
                    .chargedAt(createdAt)
                    .build());
        }
        return reservation;
    }

    public Folio folioOf(Reservation reservation) {
        return entityManager
            .createQuery("SELECT folio FROM Folio folio WHERE folio.reservation.reservationId = :id", Folio.class)
            .setParameter("id", reservation.getReservationId())
            .getSingleResult();
    }

    /** Pago de recepción (CASH), con tarjeta histórica (CARD) o de Wompi (WOMPI, con su transacción). */
    public Payment payment(Folio folio, String amount, String method, PaymentStatus status, LocalDateTime paidAt) {
        Payment payment = Payment
            .builder()
                .folio(folio)
                .amount(new BigDecimal(amount))
                .paymentMethod(method)
                .status(status)
                .paidAt(paidAt)
                .wompiTransactionId("WOMPI".equals(method) ? "fixture-tx-" + next() : null)
                .build();
        entityManager.persist(payment);
        return payment;
    }

    public Refund refund(Folio folio, String amount, String method, PaymentStatus status, LocalDateTime refundedAt) {
        Refund refund = Refund
            .builder()
                .folio(folio)
                .amount(new BigDecimal(amount))
                .refundMethod(method)
                .reason(RefundReason.CANCELLATION)
                .status(status)
                .notes("")
                .refundedAt(refundedAt)
                .build();
        entityManager.persist(refund);
        return refund;
    }

    /** Plan AtlanPlus+ con un medio de pago autorizado en Wompi. */
    public Subscription subscription(Client client, LocalDate renewalDate, SubscriptionStatus status) {
        Subscription subscription = Subscription
            .builder()
                .client(client)
                .renewalDate(renewalDate)
                .status(status)
                .wompiPaymentSourceId(9000L + next())
                .build();
        entityManager.persist(subscription);
        return subscription;
    }

    /** Folio mensual del plan con su fecha de facturación, como lo crea SubscriptionService. */
    public Folio subscriptionFolio(Client client, Subscription subscription, LocalDate billingDate, FolioStatus status) {
        Folio folio = Folio
            .builder()
                .subscription(subscription)
                .billingClientId(client.getClientId())
                .concept(FolioConcept.SUBSCRIPTION)
                .billingDate(billingDate)
                .total(new BigDecimal("1000000.00"))
                .issuedAt(billingDate.atStartOfDay())
                .status(status)
                .build();
        entityManager.persist(folio);
        return folio;
    }

    private String encoded() {
        return passwords == null ? PASSWORD : passwords.encode(PASSWORD);
    }
}
