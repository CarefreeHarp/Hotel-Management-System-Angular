package com.example.demo.service;

import com.example.demo.entities.Role;
import com.example.demo.entities.User;
import com.example.demo.exception.FieldException;
import com.example.demo.repository.RoleRepository;
import com.example.demo.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Administra los roles disponibles y los asigna a las cuentas. */
@Service
public class RoleService {
    private final RoleRepository roles;
    private final UserRepository users;
    private final EntityManager entityManager;

    public RoleService(
        RoleRepository roles,
        UserRepository users,
        EntityManager entityManager
    ) {
        this.roles = roles;
        this.users = users;
        this.entityManager = entityManager;
    }

    /** Crea los cinco roles conocidos al preparar los datos de demostración. */
    @Transactional
    public void ensureRoles() {
        for (String name : List.of(
            "JANITOR",
            "LABORER",
            "OPERATOR",
            "ADMIN",
            "CLIENT"
        )) {
            findOrCreate(name);
        }
    }

    /** Rechaza correos que ya identifican otra cuenta, sin distinguir mayúsculas. */
    public void checkEmailAvailable(
        String email,
        Integer currentUserId
    ) {
        User existing = users
            .findByEmailIgnoreCase(email.trim())
            .orElse(null);
        if (existing != null && !existing
            .getId()
            .equals(currentUserId)) {
            throw new FieldException(
                HttpStatus.CONFLICT,
                "email",
                "Another account already uses this email."
            );
        }
    }

    /** Prepara la cuenta y asigna el rol del perfil antes de persistirla. */
    @Transactional
    public User createUser(
        String email,
        String encodedPassword,
        String roleName
    ) {
        User user = User
            .builder()
            .email(email)
            .password(encodedPassword)
            .build();
        user
            .getRoles()
            .add(findOrCreate(roleName));
        return user;
    }

    /** Cambia únicamente el rol asociado al oficio y conserva los demás roles. */
    @Transactional
    public void changeWorkerRole(
        User user,
        String roleName
    ) {
        user
            .getRoles()
            .removeIf(role -> isWorkerRole(role.getName()));
        user
            .getRoles()
            .add(findOrCreate(roleName));
    }

    private boolean isWorkerRole(String name) {
        return name.equals("JANITOR") || name.equals("LABORER");
    }

    /** Retira el rol del perfil borrado. Solo elimina la cuenta si no conserva otros perfiles. */
    @Transactional
    public void removeProfile(
        User user,
        String roleName
    ) {
        // La baja del perfil debe llegar a la base antes de comprobar los perfiles restantes.
        entityManager.flush();
        user
            .getRoles()
            .removeIf(role -> role
                .getName()
                .equals(roleName));
        long remaining = 0;
        for (String entity : List.of(
            "Client",
            "Administrator",
            "Operator",
            "Worker"
        )) {
            remaining += entityManager
                .createQuery(
                    "SELECT COUNT(profile) FROM " + entity + " profile WHERE profile.user.id = :userId",
                    Long.class
                )
                .setParameter(
                    "userId",
                    user.getId()
                )
                .getSingleResult();
        }
        if (remaining == 0) {
            users.delete(user);
        }
    }

    private Role findOrCreate(String name) {
        return roles
            .findByName(name)
            .orElseGet(() -> roles.save(new Role(name)));
    }
}
