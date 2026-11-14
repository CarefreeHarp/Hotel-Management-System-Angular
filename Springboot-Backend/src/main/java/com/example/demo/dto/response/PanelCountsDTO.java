package com.example.demo.dto.response;

/** Totales visibles en el panel de administración. */
public record PanelCountsDTO(
    long services,
    long roomTypes,
    long rooms,
    long clients,
    long administrators,
    long operators,
    long workers,
    long reservations
) { }
