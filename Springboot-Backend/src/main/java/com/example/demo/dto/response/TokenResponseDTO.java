package com.example.demo.dto.response;

// La renovación entrega solo la nueva credencial. El perfil ya está disponible en la sesión.
public record TokenResponseDTO(String token) {}
