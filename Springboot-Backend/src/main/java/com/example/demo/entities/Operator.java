package com.example.demo.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.example.demo.validation.OnCreate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.Transient;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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

@Data
@Entity
@Table(name = "operator")
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = { "admin", "password" })
public class Operator {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "operator_id")
    // Identificador del operario. Restricciones: Clave primaria única y autogenerada. Se conserva el id de la ruta al editar.
    private Integer operatorId;
    @Column(nullable = false, length = 60)
    @NotBlank(message = "Enter the operator's first name.")
    @Size(max = 60, message = "The first name cannot exceed 60 characters.")
    // Nombre del registro. Restricciones: Obligatorio. Máximo 60 caracteres.
    private String name;
    @Column(nullable = false, length = 60)
    @NotBlank(message = "Enter the operator's last name.")
    @Size(max = 60, message = "The last name cannot exceed 60 characters.")
    // Apellido de la persona. Restricciones: Obligatorio. Máximo 60 caracteres.
    private String lastName;
    @Transient
    @NotBlank(message = "Enter the email address.")
    @Size(max = 100, message = "The email address cannot exceed 100 characters.")
    @Email(regexp = "[^\\s@]+@[^\\s@]+\\.[^\\s@]+", message = "Enter a valid email address, for example name@atlansuites.com.")
    // Correo electrónico de contacto e inicio de sesión. Restricciones: Obligatorio. Formato de correo. Máximo 100 caracteres. Único entre operarios y administradores.
    private String email;
    @Transient
    @NotBlank(groups = OnCreate.class, message = "Enter a password.")
    @Size(min = 8, max = 255, groups = OnCreate.class, message = "The password must have between 8 and 255 characters.")
    // Contraseña de la cuenta. Restricciones: Obligatoria al crear, entre 8 y 255 caracteres. Se conserva al actualizar.
    private String password;
    @JsonIgnore
    @ManyToOne(optional = false)
    @JoinColumn(name = "admin_id", nullable = false)
    @NotNull(message = "Select the administrator in charge of this operator.")
    // Administrador responsable del operario. Restricciones: Obligatorio. admin.adminId debe ser un administrador existente. Los campos adicionales recibidos no modifican ese registro.
    private Administrator admin;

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
