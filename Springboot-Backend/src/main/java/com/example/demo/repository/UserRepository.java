package com.example.demo.repository;

import com.example.demo.entities.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** Consultas de las credenciales compartidas de cada cuenta. */
public interface UserRepository extends JpaRepository<User, Integer> {
    Optional<User> findByEmailIgnoreCase(String email);

    // Cambia solo la preferencia y evita sobrescribir credenciales modificadas en paralelo.
    @Modifying
    @Transactional
    @Query("""
        UPDATE User account
        SET account.preferredLanguage = :language
        WHERE account.id = :id
        """)
    int updatePreferredLanguage(
        @Param("id") Integer id,
        @Param("language") String language
    );

    // Recupera las autoridades junto con la cuenta antes de salir de la consulta del filtro.
    @EntityGraph(attributePaths = "roles")
    Optional<User> findWithRolesById(Integer id);
}
