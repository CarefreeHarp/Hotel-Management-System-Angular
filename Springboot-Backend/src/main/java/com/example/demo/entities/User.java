package com.example.demo.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Credenciales compartidas y roles de una cuenta. */
@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    // Identificador autogenerado de la cuenta.
    private Integer id;

    @Column(nullable = false, unique = true, length = 100)
    // Correo único empleado para acceder a la cuenta.
    private String email;

    @Column(nullable = false, length = 255)
    // Contraseña codificada antes de guardar la cuenta.
    private String password;

    @Builder.Default
    @Column(name = "preferred_language", nullable = false, length = 2, columnDefinition = "varchar(2) default 'en'")
    // Idioma de la cuenta para documentos y notificaciones. Las cuentas nuevas empiezan en inglés.
    private String preferredLanguage = "en";

    // Cumpleaños opcional: solo día y mes, sin año. Ambos se guardan o se borran juntos.
    // Decide el ornamento de la portada y de los documentos personales de la cuenta.
    @Column(name = "birthday_month")
    private Integer birthdayMonth;

    @Column(name = "birthday_day")
    private Integer birthdayDay;

    @JsonIgnore
    @ManyToMany
    @JoinTable(
        name = "user_roles",
        joinColumns = @JoinColumn(name = "user_id"),
        inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    @Builder.Default
    // Roles asignados a la cuenta mediante la tabla intermedia.
    private Set<Role> roles = new HashSet<>();
}
