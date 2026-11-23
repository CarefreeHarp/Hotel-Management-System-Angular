package com.example.demo.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Resumen público de calificaciones. El promedio y el total cuentan todas las calificaciones; la lista
 * solo trae las más recientes que tienen comentario, sin filtrar por puntuación.
 */
@JsonInclude(JsonInclude
    .Include
    .NON_NULL)
public record PublicReviewsDTO(
    Double average,
    long count,
    List<PublicReviewDTO> reviews
) { }
