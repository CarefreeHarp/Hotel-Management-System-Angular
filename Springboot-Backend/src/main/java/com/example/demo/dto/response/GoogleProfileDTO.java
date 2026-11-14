package com.example.demo.dto.response;

/** Datos verificados que permiten completar el registro. */
public record GoogleProfileDTO(
    String name,
    String lastName,
    String email
) { }
