package com.example.demo.security;

import static org.springframework.security.core.userdetails.User.withUsername;

import com.example.demo.entities.User;
import com.example.demo.repository.UserRepository;
import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Adapta la cuenta y sus roles de la base de datos al autenticador de Spring Security. */
@Service
public class CustomUserDetailsService implements UserDetailsService {
    private final UserRepository users;

    public CustomUserDetailsService(UserRepository users) {
        this.users = users;
    }

    /** Busca la cuenta por correo y entrega a Spring su hash y sus autoridades sin exponerlos al cliente. */
    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) {
        // El login usa el correo para encontrar una cuenta única sin distinguir mayúsculas y minúsculas.
        // Si no existe, Spring convierte el fallo en un rechazo genérico de credenciales.
        User account = users
            .findByEmailIgnoreCase(email.trim())
            .orElseThrow(() -> new UsernameNotFoundException("Account not found."));
        // La transacción permite cargar los roles asociados antes de cerrar el contexto de persistencia.
        // Los nombres coinciden con hasAuthority en SecurityConfig y no usan el prefijo ROLE_.
        List<SimpleGrantedAuthority> authorities = account
            .getRoles()
            .stream()
            .map(role -> new SimpleGrantedAuthority(role.getName()))
            .toList();
        // Este UserDetails entrega el hash a Spring para comparar BCrypt dentro del servidor.
        // No es el DTO de respuesta y no se envía al navegador.
        return withUsername(account.getEmail())
            .password(account.getPassword())
            .authorities(authorities)
            .build();
    }
}
