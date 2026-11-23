package com.example.demo.service;

import com.example.demo.entities.AccountToken;
import com.example.demo.entities.Client;
import com.example.demo.entities.enums.NotificationType;
import com.example.demo.repository.AccountTokenRepository;
import com.example.demo.repository.ClientRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/** Confirmación y recuperación con enlaces aleatorios, caducidad real y consumo único. */
@Service
@Transactional
public class AccountEmailService {
    private final AccountTokenRepository tokens;
    private final ClientRepository clients;
    private final ClientMailService mail;
    private final PasswordEncoder passwords;
    private final DocumentLanguageService languages;
    private final NotificationService notifications;
    private final String frontend;

    public AccountEmailService(AccountTokenRepository tokens, ClientRepository clients, ClientMailService mail,
            PasswordEncoder passwords, DocumentLanguageService languages, NotificationService notifications,
            @Value("${app.frontend-url:http://localhost:4200}") String frontend) {
        this.tokens = tokens;
        this.clients = clients;
        this.mail = mail;
        this.passwords = passwords;
        this.languages = languages;
        this.notifications = notifications;
        // La URL se configura en el servidor; nunca se construye desde el encabezado Host del solicitante.
        this.frontend = frontend.replaceAll("/+$", "");
    }

    /** Encola el enlace para confirmar un correo cambiado en el perfil. */
    public void sendEmailChangeConfirmation(Client client) {
        issue(
            client,
            "VERIFY",
            86400
        );
    }

    /** Las altas antiguas que esperaban confirmación no habían generado un aviso de cambio. */
    @Transactional(readOnly = true)
    public boolean isEmailChangePending(Client client) {
        return !client.isEmailVerified() && notifications.hasEmailChangeNotice(client.getUser());
    }

    public void request(String email, boolean recovery) {
        Client found = clients
            .findByEmailIgnoreCase(email.trim())
            .orElse(null);
        if (found == null) return;
        // Mantiene un orden único de bloqueo para solicitudes y consumo de enlaces.
        Client client = clients
            .lockForSubscription(found.getClientId())
            .orElseThrow();
        if (recovery) {
            issue(client, "RESET", 1800);
        } else if (isEmailChangePending(client)) {
            sendEmailChangeConfirmation(client);
        }
    }

    private void issue(Client client, String purpose, long seconds) {
        Instant now = Instant.now();
        // El reloj de pruebas del hotel no cambia la vigencia de enlaces de seguridad.
        if (tokens.existsByClientIdAndEmailAndPurposeAndCreatedAtAfter(client.getClientId(), client.getEmail(), purpose, now.minusSeconds(60))) return;
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        String raw = Base64
            .getUrlEncoder()
            .withoutPadding()
            .encodeToString(random);
        AccountToken token = new AccountToken();
        token.setDigest(digest(raw));
        token.setClientId(client.getClientId());
        token.setEmail(client.getEmail());
        token.setPurpose(purpose);
        token.setCreatedAt(now);
        token.setExpiresAt(now.plusSeconds(seconds));
        tokens.save(token);
        String url = frontend + "/account-email?mode=" + (purpose.equals("RESET") ? "reset" : "verify") + "&token=" + raw;
        JsonNode message = languages.translations(languages.forEmail(client.getEmail())).path("documentMail");
        boolean recovery = purpose.equals("RESET");
        String subject = "Atlan Suites - " + message.path(recovery ? "resetSubject" : "verifySubject").asText();
        String body = message.path(recovery ? "resetBody" : "verifyBody").asText();
        mail.enqueue(
            client.getEmail(),
            subject,
            body + "\n\n" + url + "\n\n" + message.path("securityNote").asText(),
            null,
            null,
            token.getExpiresAt()
        );
    }

    public void consume(String raw, String password, boolean recovery) {
        if (raw == null || !raw.matches("[A-Za-z0-9_-]{43}")) throw invalid();
        AccountToken found = tokens
            .findByDigest(digest(raw))
            .orElseThrow(this::invalid);
        Client client = clients
            .lockForSubscription(found.getClientId())
            .orElseThrow(this::invalid);
        AccountToken token = tokens
            .lockByDigest(found.getDigest())
            .orElseThrow(this::invalid);
        String purpose = recovery ? "RESET" : "VERIFY";
        if (!purpose.equals(token.getPurpose()) || token.getConsumedAt() != null
                || !Instant
                    .now()
                    .isBefore(token.getExpiresAt()) || !token
                    .getEmail()
                    .equalsIgnoreCase(client.getEmail())) throw invalid();
        if (recovery) {
            if (password == null || password.length() < 8 || password.length() > 255 || password.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a password with 8 to 255 characters.");
            }
            client.setPassword(passwords.encode(password));
            client
                .getUser()
                .setPassword(client.getPassword());
            tokens.consumeAll(client.getClientId(), "RESET", Instant.now());
        }
        // Usar un enlace enviado al correo también demuestra acceso a ese buzón.
        client.setEmailVerified(true);
        token.setConsumedAt(Instant.now());
        // El aviso de correo por confirmar (C24) ya no requiere acción.
        notifications.markTypeRead(client.getUser(), NotificationType.EMAIL_CONFIRMATION_PENDING);
    }

    private String digest(String value) {
        try {
            return HexFormat
                .of()
                .formatHex(MessageDigest
                .getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "This link is invalid, expired or already used.");
    }
}
