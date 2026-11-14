package com.example.demo.dto.request;

import com.example.demo.entities.Administrator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Recibe los campos editables del administrador sin pedir su contraseña.
 * El servicio conserva el identificador de la ruta y la contraseña almacenada.
 */
public record AdministratorUpdateRequestDTO(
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
    String email
) {

    public Administrator toAdministrator() {
        return Administrator
            .builder()
            .name(name)
            .email(email)
            .build();
    }
}
