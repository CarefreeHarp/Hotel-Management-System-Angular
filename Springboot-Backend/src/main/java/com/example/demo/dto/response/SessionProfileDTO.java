package com.example.demo.dto.response;

import java.util.List;

// Datos mínimos de navegación de la cuenta autenticada. No incluyen el JWT ni credenciales.
public record SessionProfileDTO(
    List<String> roles,
    String name,
    Integer clientId,
    Integer adminId,
    Integer operatorId,
    Integer workerId
) {}
