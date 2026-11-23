package com.example.demo.dto.response;

import com.example.demo.entities.Client;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Datos del detalle, formulario y perfil que necesita el navegador.
 * Omite la contraseña, el identificador de Google y el estado interno de verificación.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ClientDetailDTO {
    private Integer clientId;
    private String name;
    private String lastName;
    private String nationalId;
    private String phone;
    private String email;
    private String profilePhoto;
    // Cumpleaños opcional de la cuenta (día y mes). El formulario de perfil lo muestra y lo devuelve al guardar.
    private Integer birthdayMonth;
    private Integer birthdayDay;
    // País de origen (ISO 3166-1 alfa-2). ZZ significa «sin informar».
    private String countryCode;

    public static ClientDetailDTO fromClient(Client client) {
        return new ClientDetailDTO(
            client.getClientId(),
            client.getName(),
            client.getLastName(),
            client.getNationalId(),
            client.getPhone(),
            client.getEmail(),
            client.getProfilePhoto(),
            client.getBirthdayMonth(),
            client.getBirthdayDay(),
            client.getCountryCode()
        );
    }
}
