package com.example.demo.service.Mock;

import static org.assertj.core.api.Assertions.entry;

import com.example.demo.exception.FieldException;
import com.example.demo.service.GuestOrigins;
import java.util.HashMap;
import java.util.Map;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Prueba las reglas del desglose de huéspedes por país sin cargar Spring ni ejecutar SQL:
 * códigos ISO, «sin informar», ajustes del número de huéspedes y correcciones del titular.
 * En cada ajuste la suma debe seguir igual a guestCount y ningún país puede repetirse.
 */
public class GuestOriginsTestMock {

    // ---------- Códigos de país ----------

    @Test
    public void GuestOrigins_normalize_EmptyValueIsUnknown() {
        // act + assert
        // Sin dato, el país queda «sin informar»: el campo es opcional en los formularios.
        Assertions
            .assertThat(GuestOrigins.normalize(null))
            .isEqualTo("ZZ");
        Assertions
            .assertThat(GuestOrigins.normalize("  "))
            .isEqualTo("ZZ");
    }

    @Test
    public void GuestOrigins_normalize_IsoCodeIsStoredUppercase() {
        // act + assert
        Assertions
            .assertThat(GuestOrigins.normalize(" co "))
            .isEqualTo("CO");
        Assertions
            .assertThat(GuestOrigins.normalize("ZZ"))
            .isEqualTo("ZZ");
    }

    @Test
    public void GuestOrigins_normalize_UnknownCodeIsRejectedOnItsField() {
        // act + assert
        // XX no es un código ISO 3166-1. El error se asocia al campo para que Angular lo muestre debajo.
        Assertions
            .assertThatThrownBy(() -> GuestOrigins.normalize("XX"))
            .isInstanceOfSatisfying(FieldException.class, error -> Assertions
                .assertThat(error.getFieldErrors())
                .containsExactly(entry("countryCode", "Choose a country from the list.")));
    }

    // ---------- Cambios en el número de huéspedes ----------

    @Test
    public void GuestOrigins_allFrom_EveryGuestTakesTheHolderCountry() {
        // act
        Map<String, Integer> origins = GuestOrigins.allFrom("CO", 3);

        // assert
        Assertions
            .assertThat(origins)
            .containsExactly(entry("CO", 3));
    }

    @Test
    public void GuestOrigins_resize_NewGuestsTakeTheHolderCountry() {
        // arrange
        Map<String, Integer> origins = new HashMap<>(Map.of("CO", 1, "MX", 1));

        // act
        GuestOrigins.resize(origins, 2, 4, "CO");

        // assert
        // Se suma a la fila existente del titular: no aparece un segundo CO.
        Assertions
            .assertThat(origins)
            .containsOnly(entry("CO", 3), entry("MX", 1));
    }

    @Test
    public void GuestOrigins_resize_RemovesUnknownFirstThenHolderThenLargest() {
        // arrange
        Map<String, Integer> origins = new HashMap<>(Map.of("ZZ", 1, "CO", 2, "MX", 2, "PE", 1));

        // act
        GuestOrigins.resize(origins, 6, 2, "CO");

        // assert
        // Se descuentan ZZ (1), los dos del titular CO y uno de MX, el mayor de los restantes. Suma 2.
        Assertions
            .assertThat(origins)
            .containsOnly(entry("MX", 1), entry("PE", 1));
        Assertions
            .assertThat(GuestOrigins.total(origins))
            .isEqualTo(2);
    }

    @Test
    public void GuestOrigins_resize_HistoricWithoutOriginsKeepsPreviousGuestsUnknown() {
        // arrange
        // Una reserva antigua sin desglose: sus dos huéspedes no informaron el país.
        Map<String, Integer> origins = new HashMap<>();

        // act
        GuestOrigins.resize(origins, 2, 3, "GB");

        // assert
        // Solo la plaza nueva toma el país del titular.
        Assertions
            .assertThat(origins)
            .containsOnly(entry("ZZ", 2), entry("GB", 1));
    }

    @Test
    public void GuestOrigins_resize_SameCountLeavesOriginsUntouched() {
        // arrange
        Map<String, Integer> origins = new HashMap<>(Map.of("CO", 2, "MX", 1));

        // act
        // Corregir el estado o las fechas no cambia el número de huéspedes.
        GuestOrigins.resize(origins, 3, 3, "CO");

        // assert
        Assertions
            .assertThat(origins)
            .containsOnly(entry("CO", 2), entry("MX", 1));
    }

    // ---------- Corrección del país del titular ----------

    @Test
    public void GuestOrigins_move_MergesIntoAnExistingCountryWithoutDuplicates() {
        // arrange
        Map<String, Integer> origins = new HashMap<>(Map.of("CO", 2, "MX", 1));

        // act
        GuestOrigins.move(origins, "CO", "MX");

        // assert
        Assertions
            .assertThat(origins)
            .containsExactly(entry("MX", 3));
    }

    @Test
    public void GuestOrigins_move_UnknownGuestsTakeTheNewCountry() {
        // arrange
        Map<String, Integer> origins = new HashMap<>(Map.of("ZZ", 2));

        // act
        GuestOrigins.move(origins, "ZZ", "AU");

        // assert
        Assertions
            .assertThat(origins)
            .containsExactly(entry("AU", 2));
    }
}
