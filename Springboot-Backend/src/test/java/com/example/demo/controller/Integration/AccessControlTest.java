package com.example.demo.controller.Integration;

import com.example.demo.entities.Administrator;
import com.example.demo.entities.Client;
import com.example.demo.entities.Operator;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.Worker;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.entities.enums.WorkerType;
import com.example.demo.security.JWTGenerator;
import com.example.demo.service.RoleService;
import com.example.demo.service.TimeService;
import com.example.demo.support.HotelFixtures;
import jakarta.persistence.EntityManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * I11. Quién puede ver y tocar cada cosa, probado por HTTP real con tokens JWT: SecurityConfig decide
 * por rol y los controladores comprueban la titularidad. Bruno no puede ver, editar, cancelar, calificar,
 * descargar ni pagar la reserva de Ana; un operario no cobra a nombre de otro; un trabajador no ve las
 * habitaciones de otro. Base H2 propia porque el servidor lee los datos confirmados desde otro hilo.
 */
@SpringBootTest(webEnvironment = SpringBootTest
    .WebEnvironment
    .RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:accessdb;DB_CLOSE_DELAY=-1",
        "app.mail.enabled=false"
})
@ActiveProfiles("test")
@DirtiesContext
// Una instancia para toda la clase: las cuentas se guardan una sola vez.
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class AccessControlTest {

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private RoleService roleService;

    @Autowired
    private PasswordEncoder passwords;

    @Autowired
    private JWTGenerator tokens;

    @Autowired
    private TimeService timeService;

    private final HttpClient http = HttpClient.newHttpClient();

    private Integer reservationId;
    private Integer anaId;
    private Integer brunoId;
    private Integer firstOperatorId;
    private Integer firstWorkerId;
    private String anaEmail;
    private String ana;
    private String bruno;
    private String firstOperator;
    private String secondOperator;
    private String firstJanitor;
    private String secondJanitor;
    private LocalDate checkIn;

    @BeforeAll
    public void saveAccounts() {
        checkIn = timeService
            .getCurrentDate()
            .plusDays(20);
        transactions.executeWithoutResult(status -> {
            // Contraseñas reales solo para la prueba de sesión, que inicia sesión por /auth/login.
            HotelFixtures fixtures = new HotelFixtures(entityManager, roleService, passwords);
            Client anaClient = fixtures.client("Ana");
            Client brunoClient = fixtures.client("Bruno");
            Room room = fixtures.room(fixtures.roomType("Access", "250000.00", 2), RoomStatus.AVAILABLE);
            Reservation booking = fixtures.stay(anaClient, room, checkIn, checkIn.plusDays(2), ReservationStatus.CONFIRMED);
            Administrator admin = fixtures.admin("Access Admin");
            Operator first = fixtures.operator("Primero", admin);
            Operator second = fixtures.operator("Segundo", admin);
            Worker janitor = fixtures.worker("Limpia", WorkerType.JANITOR);
            Worker otherJanitor = fixtures.worker("Otra", WorkerType.JANITOR);
            entityManager.flush();
            reservationId = booking.getReservationId();
            anaId = anaClient.getClientId();
            brunoId = brunoClient.getClientId();
            anaEmail = anaClient.getEmail();
            firstOperatorId = first.getOperatorId();
            firstWorkerId = janitor.getWorkerId();
            ana = token(anaClient.getUser().getId());
            bruno = token(brunoClient.getUser().getId());
            firstOperator = token(first.getUser().getId());
            secondOperator = token(second.getUser().getId());
            firstJanitor = token(janitor.getUser().getId());
            secondJanitor = token(otherJanitor.getUser().getId());
        });
    }

    // ---------- I11. Titularidad ----------

    @Test
    public void Ownership_otherClient_CannotReachAnasReservation() throws Exception {
        // arrange
        String reservation = "/reservations/" + reservationId;
        String edit = "{\"checkInDate\":\"" + checkIn + "\",\"checkOutDate\":\"" + checkIn.plusDays(1)
                + "\",\"guestCount\":1,\"services\":[]}";

        // act
        // Cada intento de Bruno usa un cuerpo válido: el rechazo debe venir de la titularidad, no de la validación.
        List<Check> checks = List.of(
            new Check("ver la reserva", "GET", reservation, null, bruno, 403),
            new Check("ver el detalle con pagos", "GET", reservation + "/details", null, bruno, 403),
            new Check("descargar el comprobante", "GET", reservation + "/pdf", null, bruno, 403),
            new Check("editarla como si fuera suya", "PUT", reservation + "/client?clientId=" + brunoId, edit, bruno, 403),
            new Check("editarla con la id de Ana", "PUT", reservation + "/client?clientId=" + anaId, edit, bruno, 403),
            new Check("cancelarla", "PUT", reservation + "/cancel", null, bruno, 403),
            new Check("calificarla", "POST", reservation + "/rating?clientId=" + brunoId, "{\"score\":1}", bruno, 403),
            new Check("abrir un pago", "POST", "/wompi/reservations/" + reservationId + "?clientId=" + brunoId,
                    "{\"amount\":100000}", bruno, 403),
            new Check("leer su historial", "GET", "/reservations/history?clientId=" + anaId, null, bruno, 403),
            new Check("leer su perfil", "GET", "/clients/" + anaId, null, bruno, 403),
            new Check("ver la reserva sin sesión", "GET", reservation, null, null, 401),
            // Controles: Ana sí accede a lo suyo.
            new Check("Ana ve su detalle", "GET", reservation + "/details", null, ana, 200),
            new Check("Ana lee su historial", "GET", "/reservations/history?clientId=" + anaId, null, ana, 200)
        );

        // assert
        assertAll(checks);
        // Ningún intento de Bruno cambió la reserva: sigue confirmada.
        ReservationStatus status = transactions.execute(state -> entityManager
            .find(Reservation.class, reservationId)
            .getStatus());
        Assertions
            .assertThat(status)
            .isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    public void Ownership_staff_CannotActOnBehalfOfAnotherStaffMember() throws Exception {
        // act
        List<Check> checks = List.of(
            new Check("cobrar a nombre de otro operario", "POST", "/reservations/" + reservationId
                    + "/cash-payments?operatorId=" + firstOperatorId, "{\"amount\":100000}", secondOperator, 403),
            new Check("ver las habitaciones de otro janitor", "GET", "/workers/" + firstWorkerId + "/rooms", null,
                    secondJanitor, 403),
            new Check("el janitor ve las suyas", "GET", "/workers/" + firstWorkerId + "/rooms", null, firstJanitor, 200),
            new Check("el operario ve su perfil", "GET", "/operators/" + firstOperatorId, null, firstOperator, 200),
            new Check("un operario no ve el de otro", "GET", "/operators/" + firstOperatorId, null, secondOperator, 403)
        );

        // assert
        assertAll(checks);
        Long payments = transactions.execute(state -> entityManager
            .createQuery("SELECT COUNT(p) FROM Payment p WHERE p.folio.reservation.reservationId = :id", Long.class)
            .setParameter("id", reservationId)
            .getSingleResult());
        Assertions
            .assertThat(payments)
            .isZero();
    }

    @Test
    public void Roles_administrationRoutes_AreClosedToClientsReceptionAndWorkers() throws Exception {
        // act
        LocalDate today = timeService.getCurrentDate();
        String accounting = "/accounting?from=" + today.minusDays(30) + "&to=" + today;
        List<Check> checks = List.of(
            new Check("cliente: operarios", "GET", "/operators", null, ana, 403),
            new Check("cliente: contabilidad", "GET", accounting, null, ana, 403),
            new Check("cliente: panel", "GET", "/panel/counts", null, ana, 403),
            new Check("cliente: adelantar el reloj", "POST", "/time/advance", "{\"destination\":\"2030-01-01T00:00\"}",
                    ana, 403),
            new Check("cliente: tablero de recepción", "GET", "/front-desk", null, ana, 403),
            new Check("recepción: administradores", "GET", "/administrators", null, firstOperator, 403),
            new Check("recepción: contabilidad", "GET", accounting, null, firstOperator, 403),
            new Check("recepción: reiniciar la base", "POST", "/panel/reset-database", null, firstOperator, 403),
            new Check("janitor: reservas", "GET", "/reservations", null, firstJanitor, 403),
            new Check("janitor: clientes", "GET", "/clients", null, firstJanitor, 403),
            // Control: recepción sí usa su tablero.
            new Check("recepción: su tablero", "GET", "/front-desk", null, firstOperator, 200)
        );

        // assert
        assertAll(checks);
    }

    // ---------- Utilidades ----------

    /** Una petición con el resultado HTTP que debe obtener y una descripción legible si falla. */
    private record Check(String action, String method, String path, String body, String token, int expected) { }

    private void assertAll(List<Check> checks) throws Exception {
        List<String> results = new ArrayList<>();
        for (Check check : checks) {
            results.add(check.action() + " -> " + send(check.method(), check.path(), check.body(), check.token())
                .statusCode());
        }
        SoftAssertions softly = new SoftAssertions();
        for (int index = 0; index < checks.size(); index++) {
            Check check = checks.get(index);
            softly
                .assertThat(results.get(index))
                .isEqualTo(check.action() + " -> " + check.expected());
        }
        softly.assertAll();
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest
            .newBuilder(URI.create("http://localhost:" + port + path))
            .header("Content-Type", "application/json")
            .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String token(Integer userId) {
        return tokens.generateToken(userId);
    }
}
