package com.example.demo.service;

import com.example.demo.entities.Client;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.exception.FieldException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;

/**
 * País de origen de los huéspedes. Usa códigos ISO 3166-1 alfa-2 y ZZ para «sin informar».
 * Cada reserva guarda cuántos de sus huéspedes vienen de cada país, con una sola fila por país y una
 * suma igual a guestCount. Los conteos se derivan del estado de la reserva, no de eventos: el
 * check-out o una corrección de estado nunca suman a nadie dos veces.
 */
public final class GuestOrigins {
    public static final String UNKNOWN = Client.UNKNOWN_COUNTRY;
    /** Estancias que se muestran en el mapa público: iniciadas o terminadas. */
    public static final List<ReservationStatus> COUNTED = List.of(
        ReservationStatus.CHECKED_IN,
        ReservationStatus.CHECKED_OUT
    );
    /** Estancias que todavía no terminan: corregir el país del titular también las actualiza. */
    public static final List<ReservationStatus> OPEN = List.of(
        ReservationStatus.PENDING,
        ReservationStatus.CONFIRMED,
        ReservationStatus.CHECKED_IN
    );
    // Los mismos 249 códigos que muestra el catálogo de Angular (src/app/utils/countries.ts).
    private static final Set<String> ISO_CODES = Set.copyOf(Locale.getISOCountries(Locale.IsoCountryCode.PART1_ALPHA2));

    private GuestOrigins() { }

    /** Valor que se guarda: sin dato es ZZ; un código existente se guarda en mayúsculas. */
    public static String normalize(String code) {
        if (code == null || code.isBlank()) {
            return UNKNOWN;
        }
        String upper = code
            .trim()
            .toUpperCase(Locale.ROOT);
        if (!UNKNOWN.equals(upper) && !ISO_CODES.contains(upper)) {
            throw new FieldException(HttpStatus.BAD_REQUEST, "countryCode", "Choose a country from the list.");
        }
        return upper;
    }

    /** País del titular: el del cliente que hizo la reserva, o ZZ si el cliente ya no existe. */
    public static String holder(Reservation reservation) {
        Client client = reservation.getClient();
        return client == null || client.getCountryCode() == null ? UNKNOWN : client.getCountryCode();
    }

    /** Desglose inicial de una reserva: todos los huéspedes toman el país de quien la hizo. */
    public static Map<String, Integer> allFrom(String country, int guests) {
        // Mapa modificable: Hibernate lo envuelve y los ajustes posteriores lo editan en el mismo objeto.
        Map<String, Integer> origins = new HashMap<>();
        origins.put(country == null ? UNKNOWN : country, guests);
        return origins;
    }

    public static int total(Map<String, Integer> origins) {
        int total = 0;
        for (Integer guests : origins.values()) {
            total += guests;
        }
        return total;
    }

    /**
     * Ajusta el desglose al nuevo número de huéspedes sin crear filas repetidas.
     * 1. Sin desglose (histórico), los huéspedes anteriores quedan «sin informar».
     * 2. Si aumenta, las plazas nuevas toman el país del titular.
     * 3. Si disminuye, se descuentan primero los «sin informar», luego los del titular y por último los
     *    demás países, de mayor a menor. Así se conserva la información conocida.
     */
    public static void resize(Map<String, Integer> origins, int previousGuests, int guests, String holder) {
        if (origins.isEmpty() && previousGuests > 0) {
            origins.put(UNKNOWN, previousGuests);
        }
        int difference = guests - total(origins);
        if (difference > 0) {
            origins.merge(holder, difference, Integer::sum);
            return;
        }
        List<String> order = new ArrayList<>(origins.keySet());
        order.sort(Comparator
            .comparing((String code) -> !UNKNOWN.equals(code))
            .thenComparing(code -> !code.equals(holder))
            .thenComparing(code -> -origins.get(code))
            .thenComparing(Comparator.naturalOrder()));
        int excess = -difference;
        for (String code : order) {
            if (excess == 0) {
                break;
            }
            int removed = Math.min(excess, origins.get(code));
            excess -= removed;
            if (removed == origins.get(code)) {
                origins.remove(code);
            } else {
                origins.put(code, origins.get(code) - removed);
            }
        }
    }

    /** El titular corrigió su país: sus huéspedes pasan al país nuevo y se suman a los que ya venían de él. */
    public static void move(Map<String, Integer> origins, String from, String to) {
        if (from.equals(to)) {
            return;
        }
        Integer moved = origins.remove(from);
        if (moved != null && moved > 0) {
            origins.merge(to, moved, Integer::sum);
        }
    }
}
