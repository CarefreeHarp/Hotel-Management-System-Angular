package com.example.demo.dto.response;

import com.example.demo.entities.enums.DecorationMotif;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;

/** Ornamento de la portada para la fecha hotelera indicada. Sin motivo, el día es ordinario. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DecorationDTO(LocalDate date, DecorationMotif motif) { }
