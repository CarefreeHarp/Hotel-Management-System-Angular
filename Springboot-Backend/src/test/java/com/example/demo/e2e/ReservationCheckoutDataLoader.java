package com.example.demo.e2e;

import com.example.demo.entities.Administrator;
import com.example.demo.entities.Client;
import com.example.demo.entities.Folio;
import com.example.demo.entities.Operator;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.Service;
import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.entities.enums.FolioConcept;
import com.example.demo.entities.enums.FolioStatus;
import com.example.demo.entities.enums.PaymentStatus;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.SubscriptionRepository;
import com.example.demo.service.DailyNotificationService;
import com.example.demo.service.RoleService;
import com.example.demo.service.SubscriptionService;
import com.example.demo.service.TimeCoordinator;
import com.example.demo.service.TimeService;
import com.example.demo.service.interfaces.ReservationService;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Inicializador exclusivo de la segunda E2E: vive en src/test y solo se carga mediante @Import. */
@TestConfiguration(proxyBeanMethods = false)
public class ReservationCheckoutDataLoader {
    // Cuentas ficticias conocidas para escribir las credenciales en los formularios de la interfaz.
    static final String CLIENT_EMAIL = "returning.guest@e2e.test";
    static final String CLIENT_PASSWORD = "Guest2026!";
    static final String OPERATOR_EMAIL = "operator.checkout@e2e.test";
    static final String OPERATOR_PASSWORD = "Operator2026!";
    static final String RESERVATION_CODE = "E2E-CHECKOUT-0001";
    static final BigDecimal STAY_TOTAL = new BigDecimal("750000.00");
    static final BigDecimal LAUNDRY_PRICE = new BigDecimal("30000.00");
    static final BigDecimal MINIBAR_PRICE = new BigDecimal("20000.00");

    /** Prepara el estado anterior al caso de uso. Las acciones posteriores se hacen desde Selenium. */
    @Bean
    CommandLineRunner checkoutScenario(
        EntityManager entities,
        PlatformTransactionManager transactions,
        TimeService time,
        RoleService roles,
        PasswordEncoder passwords
    ) {
        return args -> new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            LocalDate today = time.getCurrentDate();
            LocalDateTime bookedAt = today
                .minusDays(14)
                .atTime(10, 0);

            // El cliente ya está registrado y reservó catorce días antes de su llegada.
            Client client = Client
                .builder()
                .name("Returning")
                .lastName("Guest")
                    .nationalId("E2E200001")
                .phone("3001234567")
                    .email(CLIENT_EMAIL)
                .password(passwords.encode(CLIENT_PASSWORD))
                .user(roles.createUser(CLIENT_EMAIL, passwords.encode(CLIENT_PASSWORD), "CLIENT"))
                .build();
            entities.persist(client);

            // El administrador satisface la relación obligatoria de todo operador.
            Administrator admin = Administrator
                .builder()
                .name("Administrator Checkout")
                    .email("admin.checkout@e2e.test")
                .password(passwords.encode("Admin2026!"))
                .user(roles.createUser("admin.checkout@e2e.test", passwords.encode("Admin2026!"), "ADMIN"))
                .build();
            entities.persist(admin);
            Operator operator = Operator
                .builder()
                .name("Operator")
                .lastName("Checkout")
                    .email(OPERATOR_EMAIL)
                .password(passwords.encode(OPERATOR_PASSWORD))
                .user(roles.createUser(OPERATOR_EMAIL, passwords.encode(OPERATOR_PASSWORD), "OPERATOR"))
                .admin(admin)
                .build();
            entities.persist(operator);

            // La 903 es propia de este escenario y comienza disponible para hacer check-in.
            RoomType type = RoomType
                .builder()
                .name("Checkout E2E")
                    .description("Habitación para la segunda prueba de extremo a extremo.")
                    .nightlyPrice(new BigDecimal("250000.00"))
                .maxCapacity(2)
                    .mainPhoto("http://localhost:4200/images/landing-page/hero_lobby-640.webp")
                .build();
            entities.persist(type);
            Room room = Room
                .builder()
                .number(903)
                .floor(9)
                .roomType(type)
                    .activationStatus(ActivationStatus.ACTIVE)
                .status(RoomStatus.AVAILABLE)
                .build();
            entities.persist(room);

            // Los servicios solo existen en el catálogo: el operador todavía no los ha contratado.
            entities.persist(service("Laundry Service", "checkout-laundry", LAUNDRY_PRICE));
            entities.persist(service("In-room Minibar", "checkout-minibar", MINIBAR_PRICE));
            Reservation reservation = Reservation
                .builder()
                .reservationCode(RESERVATION_CODE)
                    .client(client)
                .room(room)
                .checkInDate(today)
                .checkOutDate(today.plusDays(3))
                    .guestCount(2)
                .nightlyPrice(type.getNightlyPrice())
                .total(STAY_TOTAL)
                    .status(ReservationStatus.CONFIRMED)
                .createdAt(bookedAt)
                .build();
            entities.persist(reservation);

            // Las tres noches ya están pagadas; los dos servicios dejarán exactamente $50.000 por cobrar.
            Folio folio = Folio
                .builder()
                .reservation(reservation)
                .concept(FolioConcept.RESERVATION)
                    .total(STAY_TOTAL)
                .status(FolioStatus.PAID)
                .issuedAt(bookedAt)
                .build();
            entities.persist(folio);
            entities.persist(Payment
                .builder()
                .folio(folio)
                .amount(STAY_TOTAL)
                .paymentMethod("CARD")
                    .status(PaymentStatus.APPROVED)
                .paidAt(bookedAt.plusMinutes(5))
                .build());
        });
    }

    /** Construye un servicio válido sin contratarlo ni crear cargos en el folio. */
    private Service service(String name, String slug, BigDecimal price) {
        return Service
            .builder()
            .name(name)
            .urlName(slug)
            .price(price)
            .category("Guest services")
                .description("Servicio disponible para el escenario de check-out.")
                .mainImageUrl("http://localhost:4200/images/landing-page/hero_lobby-640.webp")
                .activationStatus(ActivationStatus.ACTIVE)
            .build();
    }

    /** Activa el coordinador real solo aquí para adelantar la estancia; los otros tests siguen sin él. */
    @Bean
    TimeCoordinator checkoutClock(TimeService time, SubscriptionRepository subscriptions,
            SubscriptionService processor, ReservationService reservations, DailyNotificationService reminders,
            TaskScheduler scheduler) {
        return new TimeCoordinator(time, subscriptions, processor, reservations, reminders, scheduler);
    }
}
