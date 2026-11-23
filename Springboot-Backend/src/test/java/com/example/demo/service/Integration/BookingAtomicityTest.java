package com.example.demo.service.Integration;

import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.Service;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.service.BookingService;
import com.example.demo.service.ReservationNotificationService;
import com.example.demo.service.RoleService;
import com.example.demo.service.TimeService;
import com.example.demo.support.HotelFixtures;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * I04. Una reserva se guarda completa o no se guarda. El aviso de la reserva es lo último que se crea; si
 * falla, ya existían la reserva, su folio, el cargo del servicio y el correo con el comprobante. Todo eso debe
 * desaparecer y la habitación seguir a la venta. Base H2 propia porque el resultado se lee después del rollback.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:atomicitydb;DB_CLOSE_DELAY=-1",
    "app.mail.enabled=false"
})
@ActiveProfiles("test")
@DirtiesContext
public class BookingAtomicityTest {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private TimeService timeService;

    @Autowired
    private RoleService roleService;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private EntityManager entityManager;

    // Spy usa el servicio real y solo cambia el paso que la prueba configura para fallar.
    @MockitoSpyBean
    private ReservationNotificationService notifications;

    @Test
    public void BookingService_createReservation_FailureAtTheEndLeavesNothingBehind() {
        // arrange
        List<Object> data = transactions.execute(status -> {
            HotelFixtures fixtures = new HotelFixtures(entityManager, roleService, null);
            RoomType type = fixtures.roomType("Atomic", "250000.00", 2);
            fixtures.room(type, RoomStatus.AVAILABLE);
            Service spa = fixtures.service("Signature spa", "50000.00");
            Client guest = fixtures.client("Olga");
            return List.<Object>of(type.getRoomTypeId(), spa.getServiceId(), guest.getClientId(), guest.getEmail(), guest
                .getUser()
                .getId());
        });
        Integer typeId = (Integer) data.get(0);
        Integer spaId = (Integer) data.get(1);
        Integer clientId = (Integer) data.get(2);
        String email = (String) data.get(3);
        Integer userId = (Integer) data.get(4);
        LocalDate checkIn = timeService
            .getCurrentDate()
            .plusDays(20);
        Mockito
            .doThrow(new IllegalStateException("Notification store unavailable"))
            .when(notifications)
            .reservationCreated(ArgumentMatchers.any(), ArgumentMatchers.any());

        // act
        Throwable failure = Assertions.catchThrowable(() -> bookingService.createReservation(Reservation
            .builder()
                .client(Client
                    .builder()
                        .clientId(clientId)
                        .build())
                .room(Room
                    .builder()
                        .roomType(RoomType
                            .builder()
                                .roomTypeId(typeId)
                                .build())
                        .build())
                .checkInDate(checkIn)
                .checkOutDate(checkIn.plusDays(2))
                .guestCount(2)
                .services(List.of(Service
                    .builder()
                        .serviceId(spaId)
                        .build()))
                .build()));

        // assert
        Assertions
            .assertThat(failure)
            .hasMessageContaining("Notification store unavailable");
        // Desde otra transacción: ni reserva, ni folio, ni cargos, ni correo, ni avisos de ese intento.
        Assertions
            .assertThat(count("SELECT COUNT(r) FROM Reservation r WHERE r.client.clientId = :id", clientId))
            .isZero();
        Assertions
            .assertThat(count("SELECT COUNT(f) FROM Folio f WHERE f.reservation.client.clientId = :id", clientId))
            .isZero();
        Assertions
            .assertThat(count("SELECT COUNT(i) FROM FolioItem i WHERE i.service.serviceId = :id", spaId))
            .isZero();
        Assertions
            .assertThat(count("SELECT COUNT(n) FROM Notification n WHERE n.user.id = :id", userId))
            .isZero();
        Long mails = transactions.execute(status -> entityManager
            .createQuery("SELECT COUNT(m) FROM OutgoingMail m WHERE m.recipient = :email", Long.class)
            .setParameter("email", email)
            .getSingleResult());
        Assertions
            .assertThat(mails)
            .isZero();
        // La habitación sigue disponible para esas noches.
        Mockito.reset(notifications);
        ReservationDetailDTO retried = bookingService.createReservation(Reservation
            .builder()
                .client(Client
                    .builder()
                        .clientId(clientId)
                        .build())
                .room(Room
                    .builder()
                        .roomType(RoomType
                            .builder()
                                .roomTypeId(typeId)
                                .build())
                        .build())
                .checkInDate(checkIn)
                .checkOutDate(checkIn.plusDays(2))
                .guestCount(2)
                .build());
        Assertions
            .assertThat(retried.total())
            .isEqualByComparingTo("500000");
    }

    private Long count(String query, Integer id) {
        return transactions.execute(status -> entityManager
            .createQuery(query, Long.class)
            .setParameter("id", id)
            .getSingleResult());
    }
}
