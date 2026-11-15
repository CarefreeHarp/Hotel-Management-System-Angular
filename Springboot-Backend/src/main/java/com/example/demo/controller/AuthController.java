package com.example.demo.controller;

import com.example.demo.dto.request.LoginRequestDTO;
import com.example.demo.dto.request.LanguagePreferenceRequestDTO;
import org.springframework.web.bind.annotation.PutMapping;
import io.jsonwebtoken.JwtException;
import com.example.demo.dto.response.LoginResponseDTO;
import com.example.demo.dto.response.SessionProfileDTO;
import com.example.demo.dto.response.TokenResponseDTO;
import com.example.demo.security.JWTGenerator;
import com.example.demo.service.RevokedJWTService;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.RequestHeader;
import com.example.demo.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.GetMapping;
import com.example.demo.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Expone el acceso tradicional común a todos los tipos de cuenta. */
@RestController
@RequestMapping("/auth")
public class AuthController {
    private final AuthService auth;
    private final UserRepository users;
    private final JWTGenerator tokens;
    private final RevokedJWTService revokedTokens;

    public AuthController(
        AuthService auth,
        UserRepository users,
        JWTGenerator tokens,
        RevokedJWTService revokedTokens
    ) {
        this.auth = auth;
        this.users = users;
        this.tokens = tokens;
        this.revokedTokens = revokedTokens;
    }

    /** Recibe las credenciales validadas y devuelve el JWT y los perfiles autorizados de la cuenta. */
    @PostMapping("/login")
    public LoginResponseDTO login(@Valid @RequestBody LoginRequestDTO credentials) {
        return auth.login(credentials);
    }
    // El filtro validó el JWT y guardó la ID de users en el contexto de esta petición.
    @GetMapping("/me")
    public SessionProfileDTO currentProfile() {
        Authentication authentication = SecurityContextHolder
            .getContext()
            .getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Integer userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        return auth.profileFor(users
            .findWithRolesById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.")));
    }
    /** Cambia la preferencia de la cuenta identificada por el JWT validado. */
    @PutMapping("/language")
    public void updateLanguage(@Valid @RequestBody LanguagePreferenceRequestDTO preference) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Integer userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        int updated = users.updatePreferredLanguage(
            userId,
            preference.language()
        );
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
    }

    // La cadena de seguridad ya comprobó el JWT. Se revoca antes de entregar otro distinto.
    @PostMapping("/renew")
    public TokenResponseDTO renewToken(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        String token = bearerToken(authorization);
        try {
            Integer userId = Integer.valueOf(tokens.extractUserId(token));
            revokedTokens.revoke(
                token,
                tokens.extractExpiration(token)
            );
            return new TokenResponseDTO(tokens.generateToken(userId));
        } catch (JwtException | IllegalArgumentException exception) {
            // El token puede vencer entre la validación del filtro y la renovación.
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token has expired.", exception);
        }
    }

    // El cierre registra la revocación antes de que Angular borre su copia local.
    @PostMapping("/logout")
    public void logout(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        String token = bearerToken(authorization);
        try {
            revokedTokens.revoke(
                token,
                tokens.extractExpiration(token)
            );
        } catch (JwtException | IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token has expired.", exception);
        }
    }

    private String bearerToken(String authorization) {
        // El filtro ya rechazó encabezados Bearer inválidos antes de llegar al controlador.
        if (!authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        return authorization.substring(7).trim();
    }
}
