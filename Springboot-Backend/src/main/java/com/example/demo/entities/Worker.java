package com.example.demo.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.example.demo.entities.enums.WorkerType;
import com.example.demo.validation.OnCreate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.OneToOne;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PostLoad;
import jakarta.persistence.Transient;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * Trabajador de limpieza (janitor) o de mantenimiento (laborer). Inicia sesión desde
 * el acceso del staff y ve solo las habitaciones que le corresponden según su tipo.
 */
@Data
@Entity
@Table(name = "worker")
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Worker {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "worker_id")
    // Identificador del trabajador. Restricciones: Clave primaria única y autogenerada. Se conserva el id de la ruta al editar.
    private Integer workerId;
    @Column(nullable = false, length = 60)
    @NotBlank(message = "Enter the worker's first name.")
    @Size(max = 60, message = "The first name cannot exceed 60 characters.")
    // Nombre del registro. Restricciones: Obligatorio. Máximo 60 caracteres.
    private String name;
    @Column(nullable = false, length = 60)
    @NotBlank(message = "Enter the worker's last name.")
    @Size(max = 60, message = "The last name cannot exceed 60 characters.")
    // Apellido de la persona. Restricciones: Obligatorio. Máximo 60 caracteres.
    private String lastName;
    @Transient
    @NotBlank(message = "Enter the email address.")
    @Size(max = 100, message = "The email address cannot exceed 100 characters.")
    @Email(regexp = "[^\\s@]+@[^\\s@]+\\.[^\\s@]+", message = "Enter a valid email address, for example name@atlansuites.com.")
    // Correo electrónico de inicio de sesión. Restricciones: Obligatorio. Formato de correo. Máximo 100 caracteres. Único en todo el staff.
    private String email;
    @Transient
    @NotBlank(groups = OnCreate.class, message = "Enter a password.")
    @Size(min = 8, max = 255, groups = OnCreate.class, message = "The password must have between 8 and 255 characters.")
    // Contraseña de la cuenta. Restricciones: Obligatoria al crear, entre 8 y 255 caracteres. Se conserva al actualizar.
    @ToString.Exclude
    private String password;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @NotNull(message = "Select the worker type.")
    // Oficio del trabajador. Restricciones: Obligatorio. Enum JANITOR (limpieza) o LABORER (mantenimiento).
    private WorkerType type;
    @JsonIgnore
    @OneToOne(optional = false, cascade = { CascadeType.PERSIST, CascadeType.MERGE })
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    // Cuenta con las credenciales persistidas. El perfil mantiene su propio identificador.
    private User user;

    @PostLoad
    private void loadCredentials() {
        email = user.getEmail();
        password = user.getPassword();
    }

}
