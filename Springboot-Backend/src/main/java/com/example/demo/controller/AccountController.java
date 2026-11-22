package com.example.demo.controller;

import com.example.demo.dto.response.DecorationDTO;
import com.example.demo.service.DecorationCalendar;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Datos de la cuenta autenticada, para cualquier rol. Las rutas quedan bajo la regla general
 * de SecurityConfig (exigen JWT) y la cuenta sale siempre del token, nunca de la URL ni del cuerpo.
 * El cumpleaños se guarda desde el registro y la edición del perfil del cliente.
 */
@RestController
@RequestMapping("/account")
public class AccountController {
    private final DecorationCalendar decorations;

    public AccountController(DecorationCalendar decorations) {
        this.decorations = decorations;
    }

    /** Ornamento de la portada con sesión: el cumpleaños de la cuenta tiene prioridad sobre la festividad. */
    @GetMapping("/decoration")
    public DecorationDTO readDecoration() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Integer userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        return new DecorationDTO(
            decorations.today(),
            decorations.forUser(userId).orElse(null)
        );
    }
}
