package com.example.demo.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Token de un enlace de verificación de correo. */
public record VerificationRequestDTO(@NotBlank
@Size(max = 100)
String token) {
    // Evita incluir el token en registros de diagnóstico.
    @Override
    public String toString() {
        return "VerificationRequestDTO[redacted]";
    }
}
