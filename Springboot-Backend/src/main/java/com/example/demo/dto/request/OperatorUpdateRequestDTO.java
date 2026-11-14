package com.example.demo.dto.request;

import com.example.demo.entities.Operator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Recibe los campos editables y la referencia al administrador responsable.
 * El servicio resuelve esa referencia y conserva la contraseña del operador.
 */
public record OperatorUpdateRequestDTO(
    @NotBlank(message = "Enter the operator's first name.")
    @Size(
        max = 60,
        message = "The first name cannot exceed 60 characters."
    )
    String name,
    @NotBlank(message = "Enter the operator's last name.")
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
    @NotNull(message = "Select the administrator in charge of this operator.")
    AdministratorReferenceDTO admin
) {

    public Operator toOperator() {
        Operator operator = new Operator();
        operator.setName(name);
        operator.setLastName(lastName);
        operator.setEmail(email);
        if (admin != null) {
            operator.setAdmin(admin.toAdministrator());
        }
        return operator;
    }
}
