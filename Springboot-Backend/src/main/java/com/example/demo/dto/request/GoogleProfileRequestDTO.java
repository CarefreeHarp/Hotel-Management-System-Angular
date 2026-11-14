package com.example.demo.dto.request;

/** Token que permite consultar los datos verificados de Google. */
public record GoogleProfileRequestDTO(String credential) {
    // Evita incluir el token en registros de diagnóstico.
    @Override
    public String toString() {
        return "GoogleProfileRequestDTO[redacted]";
    }
}
