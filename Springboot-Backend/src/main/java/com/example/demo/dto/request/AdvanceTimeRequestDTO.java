package com.example.demo.dto.request;

import java.time.LocalDateTime;

/** Destino solicitado para adelantar el reloj de la aplicación. */
public record AdvanceTimeRequestDTO(LocalDateTime destination) { }
