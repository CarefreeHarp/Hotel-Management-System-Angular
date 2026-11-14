package com.example.demo.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Rol asignable a una cuenta. */
@Entity
@Table(name = "roles")
@Getter
@Setter
@NoArgsConstructor
public class Role {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    // Identificador autogenerado del rol.
    private Integer id;

    @Column(nullable = false, unique = true, length = 20)
    // Nombre único del rol usado en la aplicación.
    private String name;

    public Role(String name) {
        this.name = name;
    }
}
