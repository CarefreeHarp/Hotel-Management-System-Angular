package com.example.demo.service.Mock;

import com.example.demo.dto.response.BookingQuoteDTO;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.Service;
import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.exception.FieldException;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.repository.RoomHoldRepository;
import com.example.demo.repository.RoomRepository;
import com.example.demo.repository.RoomTypeRepository;
import com.example.demo.repository.ServiceRepository;
import com.example.demo.repository.SubscriptionRepository;
import com.example.demo.service.BookingPaymentValidator;
import com.example.demo.service.BookingService;
import com.example.demo.service.ReservationBillingService;
import com.example.demo.service.ReservationMailService;
import com.example.demo.service.ReservationNotificationService;
import com.example.demo.service.ReservationRules;
import com.example.demo.service.TimeService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * U03. La cotización que ve el cliente antes de pagar. Usa BookingService y ReservationRules reales; el
 * catálogo y el plan AtlanPlus+ son respuestas simuladas. Dos noches a COP 250.000 y un servicio de 50.000
 * suman 550.000; con el plan, el 20 % se descuenta una sola vez sobre todo el total: 440.000.
 */
@ExtendWith(MockitoExtension.class)
public class BookingQuoteTestMock {

    private static final Integer ROOM_TYPE_ID = 20;
    private static final Integer CLIENT_ID = 10;
    private static final Integer SPA_ID = 4;

    @Mock
    private SubscriptionRepository subscriptions;

    @Mock
    private RoomTypeRepository roomTypeRepository;

    @Mock
    private ServiceRepository serviceRepository;

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private ClientRepository clientRepository;

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private ReservationBillingService billingService;

    @Mock
    private ReservationMailService reservationMail;

    @Mock
    private RoomHoldRepository holds;

    @Mock
    private ReservationNotificationService notifications;

    private BookingService bookingService;
    private LocalDate checkIn;

    @BeforeEach
    public void setUp() {
        TimeService timeService = new TimeService(event -> { });
        checkIn = timeService
            .getCurrentDate()
            .plusDays(10);
        bookingService = new BookingService(
            timeService,
            subscriptions,
            roomRepository,
            roomTypeRepository,
            clientRepository,
            new ReservationRules(timeService, serviceRepository),
            reservationRepository,
            billingService,
            new BookingPaymentValidator(timeService),
            reservationMail,
            holds,
            notifications
        );
        Mockito
            .when(roomTypeRepository.findById(ROOM_TYPE_ID))
            .thenReturn(Optional.of(RoomType
                .builder()
                    .roomTypeId(ROOM_TYPE_ID)
                    .name("Deluxe")
                    .nightlyPrice(new BigDecimal("250000.00"))
                    .maxCapacity(2)
                    .build()));
    }

    @Test
    public void BookingService_quoteReservation_StayPlusServiceWithoutPlan() {
        // arrange
        Mockito
            .when(serviceRepository.findById(SPA_ID))
            .thenReturn(Optional.of(spa(ActivationStatus.ACTIVE)));

        // act
        BookingQuoteDTO quote = bookingService.quoteReservation(ROOM_TYPE_ID, checkIn, checkIn.plusDays(2), 2,
                List.of(SPA_ID), CLIENT_ID);

        // assert
        Assertions
            .assertThat(quote.nights())
            .isEqualTo(2L);
        Assertions
            .assertThat(quote.stayTotal())
            .isEqualByComparingTo("500000");
        Assertions
            .assertThat(quote.subtotal())
            .isEqualByComparingTo("550000");
        Assertions
            .assertThat(quote.total())
            .isEqualByComparingTo("550000");
        Assertions
            .assertThat(quote.discountApplied())
            .isFalse();
    }

    @Test
    public void BookingService_quoteReservation_AtlanPlusDiscountsTheWholeTotalOnce() {
        // arrange
        Mockito
            .when(serviceRepository.findById(SPA_ID))
            .thenReturn(Optional.of(spa(ActivationStatus.ACTIVE)));
        Mockito
            .when(subscriptions.existsByClient_ClientId(CLIENT_ID))
            .thenReturn(true);

        // act
        BookingQuoteDTO quote = bookingService.quoteReservation(ROOM_TYPE_ID, checkIn, checkIn.plusDays(2), 2,
                List.of(SPA_ID), CLIENT_ID);

        // assert
        // El descuento incluye el servicio (no solo el alojamiento) y no se aplica dos veces: 550.000 × 0,80.
        Assertions
            .assertThat(quote.subtotal())
            .isEqualByComparingTo("550000");
        Assertions
            .assertThat(quote.total())
            .isEqualByComparingTo("440000");
        Assertions
            .assertThat(quote.discountApplied())
            .isTrue();
    }

    @Test
    public void BookingService_quoteReservation_AnonymousVisitorGetsThePublicPrice() {
        // act
        BookingQuoteDTO quote = bookingService.quoteReservation(ROOM_TYPE_ID, checkIn, checkIn.plusDays(2), 2,
                List.of(), null);

        // assert
        // Sin sesión no se consulta ningún plan.
        Assertions
            .assertThat(quote.total())
            .isEqualByComparingTo("500000");
        Mockito
            .verifyNoInteractions(subscriptions);
    }

    @Test
    public void BookingService_quoteReservation_InactiveServiceIsNotQuoted() {
        // arrange
        Mockito
            .when(serviceRepository.findById(SPA_ID))
            .thenReturn(Optional.of(spa(ActivationStatus.INACTIVE)));

        // act + assert
        Assertions
            .assertThatThrownBy(() -> bookingService.quoteReservation(ROOM_TYPE_ID, checkIn, checkIn.plusDays(2), 2,
                    List.of(SPA_ID), CLIENT_ID))
            .isInstanceOf(FieldException.class)
            .satisfies(error -> Assertions
                .assertThat(((FieldException) error).getFieldErrors())
                .containsOnlyKeys("services"));
    }

    @Test
    public void BookingService_quoteReservation_MoreGuestsThanTheTypeAllowsIsRejected() {
        // act + assert
        Assertions
            .assertThatThrownBy(() -> bookingService.quoteReservation(ROOM_TYPE_ID, checkIn, checkIn.plusDays(2), 3,
                    List.of(), CLIENT_ID))
            .isInstanceOf(FieldException.class)
            .satisfies(error -> Assertions
                .assertThat(((FieldException) error).getFieldErrors())
                .containsOnlyKeys("guestCount"));
    }

    private static Service spa(ActivationStatus status) {
        return Service
            .builder()
                .serviceId(SPA_ID)
                .name("Signature spa")
                .price(new BigDecimal("50000.00"))
                .activationStatus(status)
                .build();
    }
}
