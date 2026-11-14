package com.example.demo.repository;

import com.example.demo.entities.Role;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso a los roles disponibles para las cuentas. */
public interface RoleRepository extends JpaRepository<Role, Integer> {
    Optional<Role> findByName(String name);
}
