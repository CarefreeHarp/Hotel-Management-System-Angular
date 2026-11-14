package com.example.demo.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * Recibe las credenciales en el cuerpo del acceso y valida que ambos campos tengan contenido.
 * La contraseña se usa para autenticar y no forma parte de las respuestas.
 */
public record LoginRequestDTO(
    @NotBlank(message = "Enter your email address.")
    String email,
    @NotBlank(message = "Enter your password.")
    String password
) {
    // Evita incluir las credenciales en la representación usada por registros de diagnóstico.
    @Override
    public String toString() {
        return "LoginRequestDTO[redacted]";
    }
}
