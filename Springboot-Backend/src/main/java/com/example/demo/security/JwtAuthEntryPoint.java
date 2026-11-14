package com.example.demo.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Traslada los rechazos de autenticación al formato de error compartido de la API. */
@Component
public class JwtAuthEntryPoint implements AuthenticationEntryPoint {
    private final HandlerExceptionResolver exceptions;

    public JwtAuthEntryPoint(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptions) {
        this.exceptions = exceptions;
    }

    /** Devuelve 401 al no haber autenticación usando el contrato JSON común de la API. */
    @Override
    public void commence(
        HttpServletRequest request,
        HttpServletResponse response,
        AuthenticationException exception
    ) {
        // Sin una identidad válida, Spring llama a este punto antes de ejecutar el controlador.
        // El resolvedor reutiliza ApiExceptionHandler para producir el JSON habitual de error con estado 401.
        exceptions.resolveException(
            request,
            response,
            null,
            new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Authentication is required."
            )
        );
    }
}
