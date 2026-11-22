package com.example.demo.controller.Integration;

import com.example.demo.entities.Client;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.User;
import com.example.demo.entities.enums.ReservationStatus;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Llama a GET /guest-countries/public por HTTP real, sin sesión, para comprobar la regla pública de
 * SecurityConfig y la forma exacta de la respuesta. Usa una base H2 propia porque los datos deben
 * confirmarse para que el servidor los lea en otro hilo; DirtiesContext la descarta al terminar.
 */
@SpringBootTest(webEnvironment = SpringBootTest
    .WebEnvironment
    .RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:guestcountriesdb;DB_CLOSE_DELAY=-1",
        "app.mail.enabled=false"
})
@ActiveProfiles("test")
@DirtiesContext
public class GuestCountryControllerTest {

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private EntityManager entityManager;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    public void GuestCountryController_readPublicCountries_AnonymousGetsOnlyCountryCodes() throws Exception {
        // arrange
        // Un grupo alojado de Colombia y México, una reserva pendiente de Francia y huéspedes sin informar.
        transactions.executeWithoutResult(status -> {
            Client client = Client
                .builder()
                    .name("Camila")
                    .lastName("Rojas")
                    .nationalId("1000000201")
                    .phone("3000000000")
                    .email("camila.public@test.com")
                    .password("password123")
                    .countryCode("CO")
                    .user(User
                        .builder()
                        .email("camila.public@test.com")
                        .password("password123")
                        .build())
                    .build();
            entityManager.persist(client);
            saveStay(client, "PUBLIC-01", ReservationStatus.CHECKED_IN, Map.of("CO", 2, "MX", 1));
            saveStay(client, "PUBLIC-02", ReservationStatus.PENDING, Map.of("FR", 1));
            saveStay(client, "PUBLIC-03", ReservationStatus.CHECKED_OUT, Map.of("ZZ", 2));
        });

        // act
        // La petición no lleva Authorization: es la misma que hace la landing sin iniciar sesión.
        HttpResponse<String> response = get("/guest-countries/public");

        // assert
        // Solo los códigos de los países representados: sin cantidades, nombres, fechas ni reservas.
        Assertions
            .assertThat(response.statusCode())
            .isEqualTo(200);
        Assertions
            .assertThat(response.body())
            .isEqualTo("{\"countries\":[\"CO\",\"MX\"]}");
    }

    @Test
    public void GuestCountryController_reservationsStayPrivate() throws Exception {
        // act
        // La excepción pública es solo esta ruta: el listado de reservas sigue exigiendo sesión.
        HttpResponse<String> response = get("/reservations");

        // assert
        Assertions
            .assertThat(response.statusCode())
            .isEqualTo(401);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(HttpRequest
            .newBuilder(URI.create("http://localhost:" + port + path))
            .GET()
            .build(), HttpResponse.BodyHandlers.ofString());
    }

    private void saveStay(Client client, String code, ReservationStatus status, Map<String, Integer> origins) {
        entityManager.persist(Reservation
            .builder()
                .reservationCode(code)
                .client(client)
                .checkInDate(LocalDate.of(2026, 4, 1))
                .checkOutDate(LocalDate.of(2026, 4, 3))
                .guestCount(origins
                    .values()
                    .stream()
                    .mapToInt(Integer::intValue)
                    .sum())
                .nightlyPrice(new BigDecimal("250000.00"))
                .status(status)
                .createdAt(LocalDateTime.of(2026, 3, 1, 10, 0))
                .guestOrigins(new HashMap<>(origins))
                .build());
    }
}
