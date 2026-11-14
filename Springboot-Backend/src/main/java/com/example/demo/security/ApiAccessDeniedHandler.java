package com.example.demo.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Devuelve el error común de la API cuando una cuenta autenticada no tiene permisos. */
@Component
public class ApiAccessDeniedHandler implements AccessDeniedHandler {
    private final HandlerExceptionResolver exceptions;

    public ApiAccessDeniedHandler(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptions) {
        this.exceptions = exceptions;
    }

    @Override
    public void handle(
        HttpServletRequest request,
        HttpServletResponse response,
        AccessDeniedException exception
    ) {
        // Spring llega aquí cuando la petición ya tiene identidad pero sus autoridades no permiten la operación.
        // Resolver el 403 directamente evita que un segundo despacho a /error lo convierta en 401.
        exceptions.resolveException(
            request,
            response,
            null,
            new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Access is denied."
            )
        );
    }
}
