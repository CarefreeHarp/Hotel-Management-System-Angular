package com.example.demo.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Token y contraseña nueva del restablecimiento. */
public record PasswordResetRequestDTO(
    @NotBlank
    @Size(max = 100)
    String token,
    @Size(max = 255)
    String password
) {
    // Evita incluir el token o la contraseña en registros de diagnóstico.
    @Override
    public String toString() {
        return "PasswordResetRequestDTO[redacted]";
    }
}
