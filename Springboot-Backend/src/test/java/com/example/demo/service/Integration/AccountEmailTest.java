package com.example.demo.service.Integration;

import com.example.demo.dto.request.LoginRequestDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.OutgoingMail;
import com.example.demo.service.AccountEmailService;
import com.example.demo.service.AuthService;
import com.example.demo.service.interfaces.ClientService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * I21. Cubre la confirmación al cambiar el correo y la recuperación de contraseña con enlaces de un solo uso.
 * El perfil de pruebas desactiva SMTP. Los enlaces se leen de la cola local y cada caso revierte sus cambios.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class AccountEmailTest {

    private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]{43})");
    private static final String PASSWORD = "Laura2026!";

    @Autowired
    private ClientService clientService;

    @Autowired
    private AccountEmailService accountEmail;

    @Autowired
    private AuthService authService;

    @PersistenceContext
    private EntityManager entityManager;

    private Client laura;

    @BeforeEach
    public void setUp() {
        laura = Client
            .builder()
                .name("Laura")
                .lastName("Mora")
                .nationalId("1700000001")
                .phone("3001112233")
                .email("laura.account@test.com")
                .password(PASSWORD)
                .build();
        clientService.register(laura);
        flushAndClear();
    }

    @Test
    public void AccountEmail_changedEmail_MustBeConfirmedAgain() {
        // arrange
        // El cambio desde el perfil deja pendiente la confirmación del nuevo buzón.
        changeEmail("laura.new@test.com");
        HttpStatusCode unconfirmed = signInStatus(
            "laura.new@test.com",
            PASSWORD
        );

        // act
        accountEmail.consume(
            lastLink("laura.new@test.com"),
            null,
            false
        );
        flushAndClear();

        // assert
        Assertions
            .assertThat(unconfirmed)
            .isEqualTo(HttpStatus.FORBIDDEN);
        Assertions
            .assertThat(authService
                .login(new LoginRequestDTO("laura.new@test.com", PASSWORD))
                .token())
            .isNotBlank();
        // El correo anterior ya no identifica la cuenta.
        Assertions
            .assertThat(signInStatus("laura.account@test.com", PASSWORD))
            .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    public void AccountEmail_recoveryLink_ChangesThePasswordOnlyOnce() {
        // arrange
        accountEmail.request(
            "laura.account@test.com",
            true
        );
        flushAndClear();
        String reset = lastLink("laura.account@test.com");

        // act
        accountEmail.consume(reset, "Nueva2026!", true);
        flushAndClear();

        // assert
        // La contraseña nueva abre la cuenta y la anterior deja de servir.
        Assertions
            .assertThat(authService
                .login(new LoginRequestDTO("laura.account@test.com", "Nueva2026!"))
                .token())
            .isNotBlank();
        Assertions
            .assertThat(signInStatus("laura.account@test.com", PASSWORD))
            .isEqualTo(HttpStatus.UNAUTHORIZED);
        // Reutilizar el mismo enlace no vuelve a cambiarla.
        Assertions
            .assertThat(consumeStatus(reset, "Otra2026!", true))
            .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions
            .assertThat(signInStatus("laura.account@test.com", "Otra2026!"))
            .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    public void AccountEmail_expiredRecoveryLink_IsRejected() {
        // arrange
        accountEmail.request(
            "laura.account@test.com",
            true
        );
        flushAndClear();
        String reset = lastLink("laura.account@test.com");
        // Pasaron los 30 minutos de vigencia del enlace.
        entityManager
            .createQuery("UPDATE AccountToken token SET token.expiresAt = :expired WHERE token.purpose = 'RESET'")
            .setParameter("expired", Instant
                .now()
                .minusSeconds(1))
            .executeUpdate();
        entityManager.clear();

        // act + assert
        Assertions
            .assertThat(consumeStatus(reset, "Nueva2026!", true))
            .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions
            .assertThat(authService
                .login(new LoginRequestDTO("laura.account@test.com", PASSWORD))
                .token())
            .isNotBlank();
    }

    @Test
    public void AccountEmail_confirmationLink_CannotResetThePassword() {
        // arrange
        // El cambio de correo genera un enlace con un propósito distinto del de recuperación.
        changeEmail("laura.new@test.com");
        String confirmation = lastLink("laura.new@test.com");

        // act
        HttpStatusCode status = consumeStatus(
            confirmation,
            "Nueva2026!",
            true
        );

        // assert
        Assertions
            .assertThat(status)
            .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // ---------- Utilidades ----------

    // Conserva los datos obligatorios del perfil y deja disponible el correo encolado por el cambio.
    private void changeEmail(String email) {
        Client profile = Client
            .builder()
                .name(laura.getName())
                .lastName(laura.getLastName())
                .nationalId(laura.getNationalId())
                .phone(laura.getPhone())
                .email(email)
                .build();
        clientService.updateProfile(
            laura.getClientId(),
            profile
        );
        flushAndClear();
    }

    /** Último enlace de la cola local para ese correo, como lo abriría el cliente. */
    private String lastLink(String email) {
        OutgoingMail mail = entityManager
            .createQuery("SELECT mail FROM OutgoingMail mail WHERE mail.recipient = :email ORDER BY mail.id DESC",
                    OutgoingMail.class)
            .setParameter("email", email)
            .setMaxResults(1)
            .getSingleResult();
        Matcher matcher = TOKEN.matcher(mail.getBody());
        Assertions
            .assertThat(matcher.find())
            .as("the queued email contains a link with a token")
            .isTrue();
        return matcher.group(1);
    }

    private HttpStatusCode signInStatus(String email, String password) {
        try {
            authService.login(new LoginRequestDTO(email, password));
            return HttpStatus.OK;
        } catch (ResponseStatusException error) {
            return error.getStatusCode();
        }
    }

    private HttpStatusCode consumeStatus(String token, String password, boolean recovery) {
        try {
            accountEmail.consume(token, password, recovery);
            return HttpStatus.OK;
        } catch (ResponseStatusException error) {
            return error.getStatusCode();
        }
    }

    // Ejecuta el SQL pendiente sin confirmar la transacción. Limpiar desacopla las entidades sin borrar filas.
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
