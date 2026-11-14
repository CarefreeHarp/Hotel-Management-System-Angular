package com.example.demo.dto.request;

import com.example.demo.entities.Administrator;
import com.example.demo.validation.OnCreate;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Recibe los datos necesarios para crear la cuenta y valida la contraseña en el grupo de creación.
 * La contraseña solo se usa como entrada. No forma parte de los DTO de respuesta.
 */
public record AdministratorCreateRequestDTO(
    @NotBlank(message = "Enter the administrator's name.")
    @Size(
        max = 60,
        message = "The name cannot exceed 60 characters."
    )
    String name,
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

    public Administrator toAdministrator() {
        return Administrator
            .builder()
            .name(name)
            .email(email)
            .password(password)
            .build();
    }

    // Evita imprimir la contraseña al registrar el objeto durante el diagnóstico.
    @Override
    public String toString() {
        return "AdministratorCreateRequestDTO[redacted]";
    }

}
