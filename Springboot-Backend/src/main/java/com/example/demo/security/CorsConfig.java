package com.example.demo.security;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/** Centraliza los orígenes autorizados para que Angular pueda usar la API desde el navegador. */
@Configuration
public class CorsConfig {
    /** Configura los orígenes permitidos y las cabeceras necesarias para las peticiones HTTP. */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        // CORS indica al navegador qué origen puede leer las respuestas de esta API.
        // No autentica al usuario ni reemplaza las reglas de acceso de Spring Security.
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(
            "http://localhost:4200",
            "https://atlansuites.com",
            "https://atlansuites-696f9.web.app",
            "https://atlansuites-696f9.firebaseapp.com"
        ));
        configuration.setAllowedMethods(List.of(
            "GET",
            "POST",
            "PUT",
            "DELETE",
            "OPTIONS",
            "HEAD"
        ));
        // El comodín permite las cabeceras solicitadas en el preflight, entre ellas Content-Type y Authorization.
        configuration.setAllowedHeaders(List.of("*"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration(
            "/**",
            configuration
        );
        return source;
    }
}
