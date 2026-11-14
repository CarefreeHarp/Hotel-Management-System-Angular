package com.example.demo.dto.request;

import com.example.demo.entities.Operator;
import com.example.demo.validation.OnCreate;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Recibe los datos de creación y el identificador del administrador responsable.
 * La referencia no modifica al administrador. El servicio busca el registro antes de guardar.
 */
public record OperatorCreateRequestDTO(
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
    AdministratorReferenceDTO admin,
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

    public Operator toOperator() {
        Operator operator = new Operator();
        operator.setName(name);
        operator.setLastName(lastName);
        operator.setEmail(email);
        if (admin != null) {
            operator.setAdmin(admin.toAdministrator());
        }
        operator.setPassword(password);
        return operator;
    }

    // Evita imprimir la contraseña al registrar el objeto durante el diagnóstico.
    @Override
    public String toString() {
        return "OperatorCreateRequestDTO[redacted]";
    }

}
