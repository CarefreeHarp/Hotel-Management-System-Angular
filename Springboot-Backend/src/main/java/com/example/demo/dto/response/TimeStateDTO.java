package com.example.demo.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;

/** El progreso se calcula sobre tiempo virtual. El error no revela detalles de persistencia. */
@JsonInclude(JsonInclude
    .Include
    .NON_NULL)
public record TimeStateDTO(
    LocalDateTime currentDateTime,
    LocalDateTime targetDateTime,
    boolean advancing,
    double progress,
    String error
) { }
