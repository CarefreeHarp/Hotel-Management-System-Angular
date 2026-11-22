package com.example.demo.service;

import com.example.demo.dto.response.GuestCountriesDTO;
import com.example.demo.dto.response.GuestCountryTotalDTO;
import com.example.demo.repository.ReservationRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Agrega el origen de los huéspedes para el mapa de la landing. La suma se hace en la base de datos
 * sobre las estancias CHECKED_IN y CHECKED_OUT; al navegador solo llegan los códigos de país.
 */
@Service
@Transactional(readOnly = true)
public class GuestCountryService {
    private final ReservationRepository reservations;

    public GuestCountryService(ReservationRepository reservations) {
        this.reservations = reservations;
    }

    /** Huéspedes por país, incluido ZZ («sin informar»), en orden alfabético. Uso interno y pruebas. */
    public Map<String, Long> guestsByCountry() {
        Map<String, Long> totals = new LinkedHashMap<>();
        for (GuestCountryTotalDTO total : reservations.sumGuestsByCountry(GuestOrigins.COUNTED)) {
            totals.put(total.countryCode(), total.guests());
        }
        return totals;
    }

    /** Países representados para la respuesta pública: sin cantidades y sin «sin informar». */
    public GuestCountriesDTO publicCountries() {
        List<String> countries = guestsByCountry()
            .entrySet()
            .stream()
            .filter(entry -> !GuestOrigins.UNKNOWN.equals(entry.getKey()) && entry.getValue() > 0)
            .map(Map.Entry::getKey)
            .toList();
        return new GuestCountriesDTO(countries);
    }
}
