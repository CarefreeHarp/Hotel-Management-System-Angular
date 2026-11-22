package com.example.demo.service;

import com.example.demo.dto.response.LoginResponseDTO;
import com.example.demo.dto.response.GoogleProfileDTO;
import com.example.demo.dto.request.GoogleLoginRequestDTO;
import com.example.demo.dto.request.GoogleProfileRequestDTO;
import com.example.demo.entities.Client;
import com.example.demo.repository.ClientRepository;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import jakarta.validation.Validator;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Resuelve el acceso y el registro de clientes identificados mediante Google. */
@Service
public class GoogleAuthService {
    private final GoogleTokenVerifier verifier;
    private final ClientRepository clients;
    private final Validator validator;
    private final PasswordEncoder passwords;
    private final RoleService roles;
    private final AuthService auth;

    public GoogleAuthService(
        GoogleTokenVerifier verifier,
        ClientRepository clients,
        Validator validator,
        PasswordEncoder passwords,
        RoleService roles,
        AuthService auth
    ) {
        this.verifier = verifier;
        this.clients = clients;
        this.validator = validator;
        this.passwords = passwords;
        this.roles = roles;
        this.auth = auth;
    }

    /** Verifica la credencial antes de devolver los datos útiles para completar el registro. */
    public GoogleProfileDTO profile(GoogleProfileRequestDTO request) {
        GoogleIdToken.Payload identity = verifier.verify(request.credential());
        return new GoogleProfileDTO(
            claim(
                identity,
                "given_name"
            ),
            claim(
                identity,
                "family_name"
            ),
            identity.getEmail()
        );
    }

    /**
     * Verifica la credencial y resuelve una cuenta vinculada, vinculable o nueva.
     * Si faltan datos del registro responde 428. Tras identificar la cuenta emite el JWT propio.
     */
    @Transactional
    public LoginResponseDTO login(GoogleLoginRequestDTO request) {
        // Nunca se usa el correo que el navegador pudiera enviar como prueba de identidad.
        // El verificador obtiene la identidad solo después de comprobar el token firmado de Google.
        GoogleIdToken.Payload identity = verifier.verify(request.credential());
        Client linked = clients
            .findByGoogleSubject(identity.getSubject())
            .orElse(null);
        if (linked != null) {
            // El subject de Google es el identificador estable que ya fue vinculado a este cliente.
            // Solo confirma el correo del perfil cuando coincide con el verificado por Google.
            if (linked
                .getEmail()
                .equalsIgnoreCase(identity.getEmail())) linked.setEmailVerified(true);
            return auth.createAuthenticatedSession(linked.getUser());
        }
        Client existing = clients
            .findByEmailIgnoreCase(identity.getEmail())
            .orElse(null);
        if (existing != null) {
            // Google solo garantiza la propiedad actual del correo en Gmail o Workspace.
            // Un correo externo verificado antiguamente no basta para vincular una cuenta existente.
            boolean authoritative = identity
                .getEmail()
                .endsWith("@gmail.com")
                    || identity.getHostedDomain() != null;
            if (!authoritative || existing.getGoogleSubject() != null) {
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Use your existing password to sign in to this account."
                );
            }
            existing.setGoogleSubject(identity.getSubject());
            existing.setEmailVerified(true);
            Client saved = clients.save(existing);
            return auth.createAuthenticatedSession(saved.getUser());
        }
        // Una cuenta nueva necesita datos que Google no proporciona para completar el perfil del hotel.
        if (request.nationalId() == null || request.phone() == null) {
            // El navegador muestra el formulario complementario. Aún no se guarda ningún cliente.
            throw new ResponseStatusException(
                HttpStatus.PRECONDITION_REQUIRED,
                "Complete your client profile."
            );
        }
        Client client = Client
            .builder()
            .googleSubject(identity.getSubject())
            .email(identity.getEmail())
                .name(trim(request.name()))
            .lastName(trim(request.lastName()))
                .nationalId(trim(request.nationalId()))
            .phone(trim(request.phone()))
                // País de origen opcional: sin elegir queda «sin informar»; un código inexistente se rechaza.
                .countryCode(GuestOrigins.normalize(request.countryCode()))
                // La foto procede del token firmado y no de una URL arbitraria enviada por el formulario.
                .profilePhoto(photo(identity))
                // Contraseña aleatoria no comunicada: no se usa el token como contraseña ni se guarda en la base.
                .password(passwords.encode(UUID
                    .randomUUID()
                    .toString()))
            .build();
        if (!validator
            .validate(client)
            .isEmpty()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Check your name, national ID and phone number."
            );
        }
        if (clients
            .findByNationalId(client.getNationalId())
            .isPresent()) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This national ID is already registered."
            );
        }
        roles.checkEmailAvailable(
            client.getEmail(),
            null
        );
        client.setUser(roles.createUser(client.getEmail(), client.getPassword(), "CLIENT"));
        DecorationCalendar.applyBirthday(client.getUser(), request.birthdayMonth(), request.birthdayDay());
        // La cuenta y el perfil se guardan en la misma transacción antes de emitir el JWT de la aplicación.
        // El token de Google no se convierte en la contraseña ni se devuelve como JWT propio.
        Client saved = clients.save(client);
        return auth.createAuthenticatedSession(saved.getUser());
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    // Algunos perfiles de Google omiten apellido o foto: en ese caso no se inventan datos.
    private String claim(GoogleIdToken.Payload identity, String field) {
        Object value = identity.get(field);
        return value instanceof String text ? text.trim() : "";
    }

    private String photo(GoogleIdToken.Payload identity) {
        String value = claim(identity, "picture");
        // Las fotos son opcionales. Una URL inválida no debe impedir crear el cliente.
        return value.length() <= 500 && value.matches("https?://\\S+") ? value : null;
    }
}
