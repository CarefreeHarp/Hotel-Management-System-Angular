package com.example.demo.controller;

import com.example.demo.service.AccountEmailService;
import com.example.demo.service.ClientMailService;
import jakarta.validation.Valid;
import com.example.demo.dto.request.EmailRequestDTO;
import com.example.demo.dto.request.VerificationRequestDTO;
import com.example.demo.dto.request.PasswordResetRequestDTO;
import com.example.demo.dto.response.EmailConfigDTO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Las solicitudes siempre responden igual para no revelar si un correo está registrado. */
@RestController
@RequestMapping("/account-email")
public class AccountEmailController {
    private final AccountEmailService accounts;
    private final ClientMailService mail;

    public AccountEmailController(
        AccountEmailService accounts,
        ClientMailService mail
    ) {
        this.accounts = accounts;
        this.mail = mail;
    }

    @GetMapping("/config")
    public EmailConfigDTO config() {
        return new EmailConfigDTO(mail.enabled());
    }

    @PostMapping("/forgot")
    public void forgot(@Valid @RequestBody EmailRequestDTO request) {
        accounts.request(
            request.email(),
            true
        );
    }

    @PostMapping("/resend")
    public void resend(@Valid @RequestBody EmailRequestDTO request) {
        accounts.request(
            request.email(),
            false
        );
    }

    // Se usa POST tras pulsar Confirmar: abrir o previsualizar un enlace no lo consume.
    @PostMapping("/verify")
    public void verify(@Valid @RequestBody VerificationRequestDTO request) {
        accounts.consume(
            request.token(),
            null,
            false
        );
    }

    @PostMapping("/reset")
    public void reset(@Valid @RequestBody PasswordResetRequestDTO request) {
        accounts.consume(
            request.token(),
            request.password(),
            true
        );
    }
}
