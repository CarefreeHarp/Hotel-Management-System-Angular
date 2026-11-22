package com.example.demo.dto.request;

import com.example.demo.entities.Client;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Recibe los campos editables del perfil sin aceptar una contraseña nueva.
 * El servicio conserva las credenciales y la identidad externa ya registradas.
 */
public record ClientUpdateRequestDTO(
    @NotBlank(message = "Enter the first name.")
    @Size(
        max = 60,
        message = "The first name cannot exceed 60 characters."
    )
    String name,
    @NotBlank(message = "Enter the last name.")
    @Size(
        max = 60,
        message = "The last name cannot exceed 60 characters."
    )
    String lastName,
    @NotBlank(message = "Enter the national ID.")
    @Pattern(
        regexp = "([\\p{L}0-9]{5,20})?",
        message = "The national ID must have 5 to 20 letters or numbers, without spaces or symbols."
    )
    String nationalId,
    @NotBlank(message = "Enter the phone number.")
    @Pattern(
        regexp = "(\\+?[0-9]{7,15})?",
        message = "Enter a phone number with 7 to 15 digits, without spaces; it may start with +."
    )
    String phone,
    @NotBlank(message = "Enter the email address.")
    @Size(
        max = 100,
        message = "The email address cannot exceed 100 characters."
    )
    @Email(
        regexp = "[^\\s@]+@[^\\s@]+\\.[^\\s@]+",
        message = "Enter a valid email address, for example name@example.com."
    )
    String email,
    @Size(
        max = 500,
        message = "The photo URL cannot exceed 500 characters."
    )
    @Pattern(
        regexp = "(https?://\\S+)?",
        message = "Enter a photo URL that starts with http:// or https://."
    )
    String profilePhoto,
    // Cumpleaños opcional: se reemplaza como los demás campos. Sin día ni mes, se borra.
    @Min(value = 1, message = "Choose a month.")
    @Max(value = 12, message = "Choose a month.")
    Integer birthdayMonth,
    @Min(value = 1, message = "Choose a day.")
    @Max(value = 31, message = "Choose a day.")
    Integer birthdayDay,
    // País de origen: se reemplaza como los demás campos. Sin valor, o con ZZ, queda «sin informar».
    @Size(max = 2, message = "Choose a country from the list.")
    String countryCode
) {

    public Client toClient() {
        Client client = new Client();
        client.setName(name);
        client.setLastName(lastName);
        client.setNationalId(nationalId);
        client.setPhone(phone);
        client.setEmail(email);
        client.setProfilePhoto(profilePhoto);
        client.setBirthdayMonth(birthdayMonth);
        client.setBirthdayDay(birthdayDay);
        client.setCountryCode(countryCode);
        return client;
    }
}
