package com.example.demo.repository;

import com.example.demo.entities.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** Consultas de las credenciales compartidas de cada cuenta. */
public interface UserRepository extends JpaRepository<User, Integer> {
    Optional<User> findByEmailIgnoreCase(String email);

    // Recupera las autoridades junto con la cuenta antes de salir de la consulta del filtro.
    @EntityGraph(attributePaths = "roles")
    Optional<User> findWithRolesById(Integer id);
}
