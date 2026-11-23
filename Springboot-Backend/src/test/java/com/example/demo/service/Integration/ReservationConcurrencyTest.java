package com.example.demo.service.Integration;

import com.example.demo.entities.Client;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.service.BookingService;
import com.example.demo.service.RoleService;
import com.example.demo.service.TimeService;
import com.example.demo.support.HotelFixtures;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * I01. Dos clientes intentan reservar a la vez la única habitación de un tipo para las mismas noches.
 * Los datos se confirman antes de competir; las dos reservas esperan en la misma barrera, arrancan juntas
 * y cada una abre su transacción, como dos peticiones HTTP. Usa una base H2 propia porque los datos deben
 * confirmarse; LOCK_TIMEOUT deja esperar a la segunda mientras la primera termina. DirtiesContext la descarta.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:concurrencydb;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
    "app.mail.enabled=false"
})
@ActiveProfiles("test")
@DirtiesContext
public class ReservationConcurrencyTest {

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

    @Test
    public void BookingService_createReservation_TwoClientsBookTheLastRoomAtOnceOnlyOneSucceeds() throws Exception {
        // arrange
        // Un tipo con una sola habitación y dos clientes. Todo queda confirmado antes de competir.
        List<Integer> ids = transactions.execute(status -> {
            HotelFixtures fixtures = new HotelFixtures(entityManager, roleService, null);
            RoomType lastType = fixtures.roomType("Last room", "300000.00", 2);
            Room only = fixtures.room(lastType, RoomStatus.AVAILABLE);
            Client ana = fixtures.client("Ana");
            Client bruno = fixtures.client("Bruno");
            return List.of(lastType.getRoomTypeId(), only.getRoomId(), ana.getClientId(), bruno.getClientId());
        });
        Integer typeId = ids.get(0);
        Integer roomId = ids.get(1);
        LocalDate checkIn = timeService
            .getCurrentDate()
            .plusDays(12);

        // act
        List<Object> outcomes = runTogether(
            () -> bookingService.createReservation(request(ids.get(2), typeId, checkIn)),
            () -> bookingService.createReservation(request(ids.get(3), typeId, checkIn))
        );

        // assert
        // Una petición reserva y la otra recibe el conflicto de disponibilidad que Angular muestra al cliente.
        Assertions
            .assertThat(outcomes)
            .filteredOn(outcome -> !(outcome instanceof Throwable))
            .hasSize(1);
        Assertions
            .assertThat(outcomes)
            .filteredOn(outcome -> outcome instanceof Throwable)
            .singleElement()
            .isInstanceOfSatisfying(ResponseStatusException.class, error -> Assertions
                .assertThat(error.getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT));
        // Releído desde otra transacción: una sola reserva y un solo folio para esa habitación.
        Long reservations = transactions.execute(status -> entityManager
            .createQuery("SELECT COUNT(reservation) FROM Reservation reservation WHERE reservation.room.roomId = :roomId",
                    Long.class)
            .setParameter("roomId", roomId)
            .getSingleResult());
        Long folios = transactions.execute(status -> entityManager
            .createQuery("SELECT COUNT(folio) FROM Folio folio WHERE folio.reservation.room.roomId = :roomId", Long.class)
            .setParameter("roomId", roomId)
            .getSingleResult());
        Assertions
            .assertThat(reservations)
            .isEqualTo(1L);
        Assertions
            .assertThat(folios)
            .isEqualTo(1L);
    }

    /** Arranca las tareas a la vez y devuelve el resultado o la excepción de cada una. */
    private static List<Object> runTogether(Callable<?> first, Callable<?> second) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<?> task : List.of(first, second)) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        return task.call();
                    } catch (Exception error) {
                        return error;
                    }
                }));
            }
            start.countDown();
            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> future : futures) {
                outcomes.add(future.get(30, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    private static Reservation request(Integer clientId, Integer typeId, LocalDate checkIn) {
        return Reservation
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
                .build();
    }
}
