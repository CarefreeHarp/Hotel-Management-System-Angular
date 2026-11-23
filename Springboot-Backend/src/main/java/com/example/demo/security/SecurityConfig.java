package com.example.demo.security;

import com.example.demo.repository.UserRepository;
import com.example.demo.service.RevokedJWTService;
import org.springframework.context.annotation.Bean;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/** Configura los filtros HTTP y el codificador compartido para las cuentas. */
@Configuration
public class SecurityConfig {
    /** Registra CORS, la respuesta 401 y las reglas HTTP en orden de mayor a menor especificidad. */
    @Bean
    public SecurityFilterChain securityFilterChain(
        HttpSecurity http,
        JwtAuthEntryPoint authenticationEntryPoint,
        ApiAccessDeniedHandler accessDeniedHandler,
        JWTGenerator tokens,
        UserRepository users,
        RevokedJWTService revokedTokens
    ) throws Exception {
        http
            // CORS se procesa en la cadena antes de la autorización, incluso para errores y solicitudes previas.
            .cors(Customizer.withDefaults())
            // Los rechazos reutilizan el formato de la API y distinguen 401 de 403.
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint(authenticationEntryPoint)
                .accessDeniedHandler(accessDeniedHandler))
            // La API conserva la configuración previa sin CSRF. Debe reevaluarse al definir el transporte de credenciales.
            .csrf(AbstractHttpConfigurer::disable)
            // STATELESS hace que cada petición se identifique de nuevo con su JWT.
            // Spring Security no conserva la identidad en una sesión HTTP entre peticiones.
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(headers -> headers.frameOptions(frame -> frame.disable()))
            // El filtro lee el JWT antes de que Spring aplique las reglas de autorización.
            // Se instancia solo aquí para evitar que el contenedor lo registre una segunda vez.
            .addFilterBefore(
                new JWTAuthenticationFilter(
                    tokens,
                    users,
                    revokedTokens,
                    authenticationEntryPoint
                ),
                UsernamePasswordAuthenticationFilter.class
            )
            .authorizeHttpRequests(requests -> requests
                // Spring usa solo la primera regla que coincida con el método y la ruta.
                // Por eso las excepciones públicas y los casos específicos van antes de las rutas generales.
                .requestMatchers(
                    HttpMethod.OPTIONS,
                    "/**"
                )
                .permitAll()
                // Se conserva la consola H2 abierta como estaba configurada. No debe exponerse en producción.
                .requestMatchers("/h2/**")
                .permitAll()
                // El registro, los accesos actuales y la recuperación siguen disponibles sin sesión.
                .requestMatchers(
                    HttpMethod.POST,
                    "/clients",
                    "/auth/login",
                    "/auth/google",
                    "/auth/google/profile",
                    "/account-email/forgot",
                    "/account-email/resend",
                    "/account-email/verify",
                    "/account-email/reset",
                    "/wompi/events",
                    // Asistente de reservas: público. Si llega un JWT válido, el filtro ya dejó la identidad para los beneficios.
                    "/assistant/chat"
                )
                .permitAll()
                // El catálogo, la disponibilidad, las reseñas y el mapa de la landing se pueden usar antes de iniciar sesión.
                // /guest-countries/public solo devuelve códigos de país agregados, sin datos personales ni de reservas.
                .requestMatchers(
                    HttpMethod.GET,
                    "/auth/google/config",
                    "/account-email/config",
                    "/time",
                    "/reservations/available-room-types",
                    "/reservations/quote",
                    "/services/catalog",
                    "/services/by-url-name/{urlName}",
                    "/ratings/public",
                    "/guest-countries/public"
                )
                .permitAll()
                .requestMatchers(
                    HttpMethod.GET,
                    "/room-types/options"
                )
                .hasAuthority("ADMIN")
                .requestMatchers(
                    HttpMethod.GET,
                    "/room-types",
                    "/room-types/{id}",
                    "/services/{id}"
                )
                .permitAll()
                .requestMatchers(
                    HttpMethod.POST,
                    "/time/advance"
                )
                .hasAuthority("ADMIN")
                .requestMatchers(
                    "/panel/**",
                    "/accounting/**",
                    "/administrators/**"
                )
                .hasAuthority("ADMIN")
                // Las autoridades coinciden con los nombres guardados en roles.
                .requestMatchers(
                    HttpMethod.GET,
                    "/operators/{id}"
                )
                // El controlador comprueba que el operador solo consulte su propio perfil.
                .hasAnyAuthority(
                    "ADMIN",
                    "OPERATOR"
                )
                .requestMatchers("/operators/**")
                .hasAuthority("ADMIN")
                .requestMatchers(
                    HttpMethod.GET,
                    "/workers/{id}",
                    "/workers/{id}/rooms"
                )
                .hasAnyAuthority(
                    "ADMIN",
                    "JANITOR",
                    "LABORER"
                )
                .requestMatchers("/workers/**")
                .hasAuthority("ADMIN")
                // La preparación de habitaciones corresponde a recepción y al personal de mantenimiento.
                .requestMatchers(
                    HttpMethod.PUT,
                    "/rooms/{id}/ready"
                )
                // El servicio contrasta el tipo de trabajador con el estado de la habitación.
                .hasAnyAuthority(
                    "OPERATOR",
                    "JANITOR",
                    "LABORER"
                )
                .requestMatchers(
                    HttpMethod.GET,
                    "/rooms",
                    "/rooms/{id}",
                    "/services"
                )
                .hasAnyAuthority(
                    "ADMIN",
                    "OPERATOR"
                )
                .requestMatchers(
                    "/rooms/**",
                    "/room-types/**",
                    "/services/**"
                )
                .hasAuthority("ADMIN")
                .requestMatchers("/front-desk/**")
                .hasAuthority("OPERATOR")
                .requestMatchers(
                    HttpMethod.GET,
                    "/clients"
                )
                .hasAnyAuthority(
                    "ADMIN",
                    "OPERATOR"
                )
                .requestMatchers(
                    HttpMethod.DELETE,
                    "/clients/{id}"
                )
                .hasAnyAuthority(
                    "ADMIN",
                    "OPERATOR",
                    "CLIENT"
                )
                // Los controladores comprueban la propiedad antes de llamar a los servicios.
                .requestMatchers("/clients/{id}")
                .hasAnyAuthority(
                    "ADMIN",
                    "OPERATOR",
                    "CLIENT"
                )
                // El personal consulta el estado del plan al abrir el perfil del cliente.
                .requestMatchers(
                    HttpMethod.GET,
                    "/subscriptions"
                )
                .hasAnyAuthority(
                    "ADMIN",
                    "OPERATOR",
                    "CLIENT"
                )
                .requestMatchers(
                    "/subscriptions/**",
                    "/wompi/**"
                )
                .hasAuthority("CLIENT")
                // Solo recepción puede registrar efectivo y realizar entradas o salidas.
                .requestMatchers(
                    HttpMethod.POST,
                    "/reservations/{id}/cash-payments"
                )
                // El controlador contrasta el operador recibido con la cuenta autenticada.
                .hasAuthority("OPERATOR")
                .requestMatchers(
                    HttpMethod.PUT,
                    "/reservations/{id}/check-in",
                    "/reservations/{id}/check-out"
                )
                .hasAuthority("OPERATOR")
                // El controlador comprueba que la reserva pertenezca al cliente autenticado.
                .requestMatchers(
                    HttpMethod.POST,
                    "/reservations/{id}/rating"
                )
                .hasAuthority("CLIENT")
                .requestMatchers(
                    HttpMethod.PUT,
                    "/reservations/{id}/client"
                )
                .hasAuthority("CLIENT")
                .requestMatchers(
                    HttpMethod.POST,
                    "/reservations",
                    "/reservations/room-holds"
                )
                .hasAuthority("CLIENT")
                .requestMatchers(
                    HttpMethod.DELETE,
                    "/reservations/{id}"
                )
                .hasAnyAuthority(
                    "ADMIN",
                    "OPERATOR"
                )
                .requestMatchers(
                    HttpMethod.PUT,
                    "/reservations/{id}/cancel"
                )
                .hasAnyAuthority(
                    "ADMIN",
                    "OPERATOR",
                    "CLIENT"
                )
                .requestMatchers(
                    HttpMethod.PUT,
                    "/reservations/{id}"
                )
                .hasAnyAuthority(
                    "ADMIN",
                    "OPERATOR"
                )
                .requestMatchers(
                    HttpMethod.GET,
                    "/reservations/**"
                )
                .hasAnyAuthority(
                    "ADMIN",
                    "OPERATOR",
                    "CLIENT"
                )
                .requestMatchers("/reservations/**")
                .hasAnyAuthority(
                    "ADMIN",
                    "OPERATOR"
                )
                // Cada cuenta lee sus propias notificaciones. El controlador comprueba el área solicitada.
                .requestMatchers("/notifications/**")
                .hasAnyAuthority(
                    "CLIENT",
                    "ADMIN",
                    "OPERATOR",
                    "JANITOR",
                    "LABORER"
                )
                // Chat entre un administrador y sus operarios. El controlador comprueba que la cuenta
                // sea el operario de la conversación o el administrador que lo tiene a cargo.
                .requestMatchers("/chats/**")
                .hasAnyAuthority(
                    "ADMIN",
                    "OPERATOR"
                )
                // Los controladores comparan las reservas solicitadas con la identidad autenticada.
                // Se exige autenticación para toda ruta que no coincida con una excepción anterior.
                .anyRequest()
                .authenticated()
            );
        return http.build();
    }

    /** Conecta la búsqueda de cuentas con la comprobación de BCrypt de Spring Security. */
    @Bean
    public AuthenticationManager authenticationManager(
        UserDetailsService userDetailsService,
        PasswordEncoder passwordEncoder
    ) {
        // El proveedor consulta UserDetailsService por correo y usa BCrypt para comparar la contraseña recibida.
        // ProviderManager coordina esa comprobación y devuelve la identidad o un error de autenticación.
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    /** Comparte BCrypt entre el registro y la comprobación de contraseñas. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
