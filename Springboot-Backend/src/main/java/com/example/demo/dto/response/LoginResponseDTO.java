package com.example.demo.dto.response;

import java.util.List;

/** Datos mínimos para conservar el token y elegir el perfil de la cuenta autenticada. */
public record LoginResponseDTO(
    String token,
    List<String> roles,
    String name,
    Integer clientId,
    Integer adminId,
    Integer operatorId,
    Integer workerId,
    String preferredLanguage
) {}
