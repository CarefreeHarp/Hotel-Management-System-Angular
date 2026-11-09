package com.example.demo.controller;

import com.example.demo.service.AccountEmailService;
import com.example.demo.service.ClientMailService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Las solicitudes siempre responden igual para no revelar si un correo está registrado. */
@RestController
@RequestMapping("/account-email")
@CrossOrigin("http://localhost:4200")
public class AccountEmailController {
    private final AccountEmailService accounts;
    private final ClientMailService mail;

    public AccountEmailController(AccountEmailService accounts, ClientMailService mail) {
        this.accounts = accounts;
        this.mail = mail;
    }

    public record EmailRequest(@NotBlank @Email @Size(max = 100) String email) { }
    public record LinkRequest(@NotBlank @Size(max = 100) String token, @Size(max = 255) String password) {
        // Spring puede registrar el cuerpo convertido a objeto en DEBUG: nunca imprime estos secretos.
        @Override public String toString() { return "LinkRequest[redacted]"; }
    }

    @GetMapping("/config")
    public Map<String, Boolean> config() { return Map.of("enabled", mail.enabled()); }

    @PostMapping("/forgot")
    public void forgot(@Valid @RequestBody EmailRequest request) { accounts.request(request.email(), true); }

    @PostMapping("/resend")
    public void resend(@Valid @RequestBody EmailRequest request) { accounts.request(request.email(), false); }

    // Se usa POST tras pulsar Confirmar: abrir o previsualizar un enlace no lo consume.
    @PostMapping("/verify")
    public void verify(@Valid @RequestBody LinkRequest request) { accounts.consume(request.token(), null, false); }

    @PostMapping("/reset")
    public void reset(@Valid @RequestBody LinkRequest request) { accounts.consume(request.token(), request.password(), true); }
}
