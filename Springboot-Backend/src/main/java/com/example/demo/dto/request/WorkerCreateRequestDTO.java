package com.example.demo.dto.request;

import com.example.demo.entities.Worker;
import com.example.demo.validation.OnCreate;
import com.example.demo.entities.enums.WorkerType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Recibe los datos y el tipo del trabajador que se va a crear.
 * La contraseña se valida solo al crear y no aparece en las respuestas.
 */
public record WorkerCreateRequestDTO(
    @NotBlank(message = "Enter the worker's first name.")
    @Size(
        max = 60,
        message = "The first name cannot exceed 60 characters."
    )
    String name,
    @NotBlank(message = "Enter the worker's last name.")
    @Size(
        max = 60,
        message = "The last name cannot exceed 60 characters."
    )
    String lastName,
    @NotBlank(message = "Enter the email address.")
    @Size(
        max = 100,
        message = "The email address cannot exceed 100 characters."
    )
    @Email(
        regexp = "[^\\s@]+@[^\\s@]+\\.[^\\s@]+",
        message = "Enter a valid email address, for example name@atlansuites.com."
    )
    String email,
    @NotNull(message = "Select the worker type.")
    WorkerType type,
    @NotBlank(
        groups = OnCreate.class,
        message = "Enter a password."
    )
    @Size(
        min = 8,
        max = 255,
        groups = OnCreate.class,
        message = "The password must have between 8 and 255 characters."
    )
    String password
) {
    public Worker toWorker() {
        return Worker
            .builder()
            .name(name)
            .lastName(lastName)
            .email(email)
            .type(type)
            .password(password)
            .build();
    }

    // Evita imprimir la contraseña al registrar el objeto durante el diagnóstico.
    @Override
    public String toString() {
        return "WorkerCreateRequestDTO[redacted]";
    }

}
