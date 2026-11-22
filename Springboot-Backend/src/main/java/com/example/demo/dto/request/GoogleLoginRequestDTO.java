package com.example.demo.dto.request;

/** Token y datos complementarios opcionales para registrar un cliente. */
public record GoogleLoginRequestDTO(
    String credential,
    String name,
    String lastName,
    String nationalId,
    String phone,
    // Cumpleaños opcional del formulario complementario. El servicio comprueba que la fecha exista.
    Integer birthdayMonth,
    Integer birthdayDay
) {
    // Evita incluir el token en registros de diagnóstico.
    @Override
    public String toString() {
        return "GoogleLoginRequestDTO[redacted]";
    }
}
