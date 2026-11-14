package com.example.demo.entities;

import com.example.demo.validation.OnCreate;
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
@Table(name = "administrator")
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = { "operators", "password" })
public class Administrator {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "admin_id")
    // Identificador del administrador. Restricciones: Clave primaria única y autogenerada. Se conserva el id de la ruta al editar.
    private Integer adminId;
    @Column(nullable = false, length = 60)
    @NotBlank(message = "Enter the administrator's name.")
    @Size(max = 60, message = "The name cannot exceed 60 characters.")
    // Nombre del registro. Restricciones: Obligatorio. Máximo 60 caracteres.
    private String name;
    @Transient
    @NotBlank(message = "Enter the email address.")
    @Size(max = 100, message = "The email address cannot exceed 100 characters.")
    @Email(regexp = "[^\\s@]+@[^\\s@]+\\.[^\\s@]+", message = "Enter a valid email address, for example name@atlansuites.com.")
    // Correo electrónico de contacto e inicio de sesión. Restricciones: Obligatorio. Formato de correo. Máximo 100 caracteres. Único entre administradores y operarios.
    private String email;
    @Transient
    @NotBlank(groups = OnCreate.class, message = "Enter a password.")
    @Size(min = 8, max = 255, groups = OnCreate.class, message = "The password must have between 8 and 255 characters.")
    // Contraseña de la cuenta. Restricciones: Obligatoria al crear, entre 8 y 255 caracteres. Se conserva al actualizar.
    private String password;
    @OneToMany(mappedBy = "admin")
    @JsonIgnore
    @EqualsAndHashCode.Exclude
    @Builder.Default
    // Operarios a cargo del administrador. Restricciones: Lado inverso de Operator.admin. No se envía en el JSON para evitar la recursión administrador → operario → administrador.
    private List<Operator> operators = new ArrayList<>();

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
