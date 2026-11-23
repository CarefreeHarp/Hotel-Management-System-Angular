package com.example.demo.service;

import com.example.demo.dto.request.LoginRequestDTO;
import com.example.demo.dto.response.LoginResponseDTO;
import com.example.demo.dto.response.SessionProfileDTO;
import com.example.demo.entities.Administrator;
import com.example.demo.entities.Client;
import com.example.demo.entities.Operator;
import com.example.demo.entities.User;
import com.example.demo.entities.Worker;
import com.example.demo.repository.AdministratorRepository;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.OperatorRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.repository.WorkerRepository;
import com.example.demo.security.JWTGenerator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Coordina la verificación de credenciales y la emisión de la respuesta de acceso. */
@Service
public class AuthService {
    private final AuthenticationManager authenticationManager;
    private final UserRepository users;
    private final ClientRepository clients;
    private final AdministratorRepository administrators;
    private final OperatorRepository operators;
    private final WorkerRepository workers;
    private final JWTGenerator tokens;
    private final AccountEmailService accountEmail;

    public AuthService(
        AuthenticationManager authenticationManager,
        UserRepository users,
        ClientRepository clients,
        AdministratorRepository administrators,
        OperatorRepository operators,
        WorkerRepository workers,
        JWTGenerator tokens,
        AccountEmailService accountEmail
    ) {
        this.authenticationManager = authenticationManager;
        this.users = users;
        this.clients = clients;
        this.administrators = administrators;
        this.operators = operators;
        this.workers = workers;
        this.tokens = tokens;
        this.accountEmail = accountEmail;
    }

    /**
     * Autentica el correo y la contraseña mediante Spring Security.
     * Rechaza las credenciales incorrectas y comprueba si un cliente tiene un cambio de correo pendiente.
     */
    @Transactional(readOnly = true)
    public LoginResponseDTO login(LoginRequestDTO credentials) {
        String email = credentials
            .email()
            .trim();
        Authentication authenticated;
        try {
            // Este objeto entrega a Spring el correo y la contraseña solo para verificar el acceso.
            // AuthenticationManager busca la cuenta mediante UserDetailsService y compara el hash con BCrypt.
            authenticated = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(
                    email,
                    credentials.password()
                )
            );
        } catch (BadCredentialsException exception) {
            // El mismo 401 cubre correo inexistente y contraseña incorrecta para no revelar qué cuenta existe.
            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Incorrect email or password."
            );
        }

        User account = users
            .findByEmailIgnoreCase(authenticated.getName())
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Incorrect email or password."
            ));
        // Solo después de comprobar la contraseña se revisa si el cliente cambió su correo y debe confirmarlo.
        boolean hasClientRole = account
            .getRoles()
            .stream()
            .anyMatch(role -> role.getName().equals("CLIENT"));
        if (hasClientRole) {
            Client client = clients
                .findByEmailIgnoreCase(account.getEmail())
                .orElseThrow();
            if (accountEmail.isEmailChangePending(client)) {
                throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Confirm your email before signing in."
                );
            }
        }
        return createAuthenticatedSession(account);
    }

    /**
     * Emite el JWT y los identificadores de perfil necesarios tras verificar la identidad.
     * El llamador debe haber autenticado la cuenta por contraseña o comprobado su identidad de Google.
     * La respuesta no contiene la contraseña ni la credencial original.
     */
    @Transactional(readOnly = true)
    public LoginResponseDTO createAuthenticatedSession(User account) {
        SessionProfileDTO profile = profileFor(account);
        return new LoginResponseDTO(
            tokens.generateToken(account.getId()),
            profile.roles(),
            profile.name(),
            profile.clientId(),
            profile.adminId(),
            profile.operatorId(),
            profile.workerId(),
            account.getPreferredLanguage()
        );
    }

    // La cuenta ya fue identificada por el filtro JWT o por una autenticación previa.
    @Transactional(readOnly = true)
    public SessionProfileDTO profileFor(User account) {
        // El correo localiza los perfiles relacionados con la misma cuenta. No se devuelve en la respuesta de acceso.
        String email = account.getEmail();
        List<String> roles = account
            .getRoles()
            .stream()
            .map(role -> role.getName())
            .sorted()
            .toList();
        // Cada tipo de perfil tiene una ID diferente de la ID de users.
        // Se consulta cada perfil indicado por los roles para que Angular sepa a qué pantalla navegar.
        Client client = null;
        Administrator admin = null;
        Operator operator = null;
        Worker worker = null;
        String name = "";
        if (roles.contains("CLIENT")) {
            client = clients
                .findByEmailIgnoreCase(email)
                .orElseThrow();
            name = client.getName();
        }
        if (roles.contains("ADMIN")) {
            admin = administrators
                .findByEmailIgnoreCase(email)
                .orElseThrow();
            name = admin.getName();
        }
        if (roles.contains("OPERATOR")) {
            operator = operators
                .findByEmailIgnoreCase(email)
                .orElseThrow();
            name = operator.getName();
        }
        if (roles.contains("JANITOR") || roles.contains("LABORER")) {
            worker = workers
                .findByEmailIgnoreCase(email)
                .orElseThrow();
            name = worker.getName();
        }
        return new SessionProfileDTO(
            roles,
            name,
            client == null ? null : client.getClientId(),
            admin == null ? null : admin.getAdminId(),
            operator == null ? null : operator.getOperatorId(),
            worker == null ? null : worker.getWorkerId()
        );
    }
}
