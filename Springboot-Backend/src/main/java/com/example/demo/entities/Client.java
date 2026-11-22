package com.example.demo.entities;

import com.example.demo.validation.OnCreate;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.OneToOne;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PostLoad;
import jakarta.persistence.Transient;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@Entity
@Table(name = "client")
// El constructor vacío permite crear la entidad a partir de los DTO de solicitud.
// El identificador también puede representar una referencia durante la reserva.
@NoArgsConstructor(onConstructor_ = @JsonCreator)
@AllArgsConstructor
@Builder
// Evita que las trazas de depuración impriman credenciales o identificadores externos.
@ToString(exclude = { "reservations", "password", "googleSubject" })
public class Client {
    // Código que ISO 3166 reserva para uso propio y CLDR usa como «región desconocida»: país «sin informar».
    public static final String UNKNOWN_COUNTRY = "ZZ";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "client_id")
    // Identificador autogenerado y autoincremental del cliente. Restricciones: Clave primaria única y autogenerada. Se conserva el id de la ruta al editar.
    private Integer clientId;
    // Identidad estable de Google: no cambia cuando cambia el correo y nunca se acepta desde el CRUD.
    @JsonIgnore
    @Column(name = "google_subject", unique = true)
    private String googleSubject;
    // Los registros anteriores se conservan verificados; el registro nuevo lo fija explícitamente en false.
    @JsonIgnore
    @Builder.Default
    @Column(name = "email_verified", nullable = false, columnDefinition = "boolean default true")
    private boolean emailVerified = true;
    @Column(nullable = false, length = 60)
    @NotBlank(message = "Enter the first name.")
    @Size(max = 60, message = "The first name cannot exceed 60 characters.")
    // Nombre del registro. Restricciones: Obligatorio. Máximo 60 caracteres.
    private String name;
    @Column(nullable = false, length = 60)
    @NotBlank(message = "Enter the last name.")
    @Size(max = 60, message = "The last name cannot exceed 60 characters.")
    // Apellido de la persona. Restricciones: Obligatorio. Máximo 60 caracteres.
    private String lastName;
    @Column(nullable = false, unique = true, length = 20)
    @NotBlank(message = "Enter the national ID.")
    @Pattern(regexp = "([\\p{L}0-9]{5,20})?", message = "The national ID must have 5 to 20 letters or numbers, without spaces or symbols.")
    // Documento de identidad del cliente. Restricciones: Obligatorio. Entre 5 y 20 letras (con tildes y ñ) o números. Único.
    private String nationalId;
    @Column(nullable = false, length = 20)
    @NotBlank(message = "Enter the phone number.")
    @Pattern(regexp = "(\\+?[0-9]{7,15})?", message = "Enter a phone number with 7 to 15 digits, without spaces; it may start with +.")
    // Teléfono de contacto. Restricciones: Obligatorio. Entre 7 y 15 dígitos, con + opcional al inicio.
    private String phone;
    @Transient
    @NotBlank(message = "Enter the email address.")
    @Size(max = 100, message = "The email address cannot exceed 100 characters.")
    @Email(regexp = "[^\\s@]+@[^\\s@]+\\.[^\\s@]+", message = "Enter a valid email address, for example name@example.com.")
    // Correo electrónico de contacto e inicio de sesión. Restricciones: Obligatorio. Formato de correo. Máximo 100 caracteres. Único.
    private String email;
    @Transient
    @NotBlank(groups = OnCreate.class, message = "Enter a password.")
    @Size(min = 8, max = 255, groups = OnCreate.class, message = "The password must have between 8 and 255 characters.")
    // Contraseña de la cuenta. Restricciones: Obligatoria al crear, entre 8 y 255 caracteres. Se conserva al actualizar.
    private String password;
    // Cumpleaños opcional (día y mes). Igual que el correo, vive en la cuenta users y aquí solo se copia.
    @Transient
    private Integer birthdayMonth;
    @Transient
    private Integer birthdayDay;
    @Builder.Default
    @Column(name = "country_code", nullable = false, length = 2, columnDefinition = "varchar(2) default 'ZZ'")
    @Pattern(regexp = "[A-Z]{2}", message = "Choose a country from the list.")
    // País de origen. Restricciones: Código ISO 3166-1 alfa-2 en mayúsculas o ZZ («sin informar», el valor inicial).
    // Las reservas nuevas lo copian para todos sus huéspedes; el servicio valida que el código exista.
    private String countryCode = UNKNOWN_COUNTRY;
    @Column(name = "profile_photo", length = 500)
    @Size(max = 500, message = "The photo URL cannot exceed 500 characters.")
    @Pattern(regexp = "(https?://\\S+)?", message = "Enter a photo URL that starts with http:// or https://.")
    // URL opcional de la foto de perfil. Restricciones: Opcional. Dirección http o https de máximo 500 caracteres.
    private String profilePhoto;
    @OneToMany(mappedBy = "client")
    @JsonIgnore
    @EqualsAndHashCode.Exclude
    @Builder.Default
    // Reservas hechas por el cliente. Restricciones: Lado inverso de Reservation.client. No se envía en el JSON: se piden aparte con GET /reservations?clientId=. Al borrar el cliente sus reservas quedan con client_id en null.
    private List<Reservation> reservations = new ArrayList<>();

    @JsonIgnore
    @OneToOne(optional = false, cascade = { CascadeType.PERSIST, CascadeType.MERGE })
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    // Cuenta con las credenciales persistidas. El perfil mantiene su propio identificador.
    private User user;

    @PostLoad
    private void loadCredentials() {
        email = user.getEmail();
        password = user.getPassword();
        birthdayMonth = user.getBirthdayMonth();
        birthdayDay = user.getBirthdayDay();
    }

}
