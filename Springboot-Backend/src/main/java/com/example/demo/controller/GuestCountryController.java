package com.example.demo.controller;

import com.example.demo.dto.response.GuestCountriesDTO;
import com.example.demo.service.GuestCountryService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Países de origen de los huéspedes para el mapa «Dónde encontrarnos» de la landing. */
@RestController
@RequestMapping("/guest-countries")
public class GuestCountryController {

    private final GuestCountryService guestCountries;

    public GuestCountryController(GuestCountryService guestCountries) {
        this.guestCountries = guestCountries;
    }

    @GetMapping("/public")
    @Operation(
        summary = "Consultar los países de los huéspedes",
        description = "Pública. Devuelve solo los códigos ISO 3166-1 alfa-2 de los países con huéspedes en estancias "
            + "iniciadas o terminadas (CHECKED_IN y CHECKED_OUT), en orden alfabético. No incluye cantidades, "
            + "nombres, fechas ni datos de reservas; los huéspedes «sin informar» (ZZ) no se publican."
    )
    public GuestCountriesDTO readPublicCountries() {
        return guestCountries.publicCountries();
    }
}
