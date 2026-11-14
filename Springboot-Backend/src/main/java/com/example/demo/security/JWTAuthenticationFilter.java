package com.example.demo.security;

import com.example.demo.entities.User;
import com.example.demo.service.RevokedJWTService;
import com.example.demo.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Autentica una petición a partir de un JWT firmado y de los roles actuales de su cuenta. */
// OncePerRequestFilter evita repetir esta autenticación dentro del mismo despacho de la petición.
public class JWTAuthenticationFilter extends OncePerRequestFilter {
    private static final String BEARER_PREFIX = "Bearer ";
    private final JWTGenerator tokens;
    private final UserRepository users;
    private final RevokedJWTService revokedTokens;
    private final JwtAuthEntryPoint authenticationEntryPoint;

    public JWTAuthenticationFilter(
        JWTGenerator tokens,
        UserRepository users,
        RevokedJWTService revokedTokens,
        JwtAuthEntryPoint authenticationEntryPoint
    ) {
        this.tokens = tokens;
        this.users = users;
        this.revokedTokens = revokedTokens;
        this.authenticationEntryPoint = authenticationEntryPoint;
    }

    /** Deja continuar las peticiones sin Bearer y rechaza los tokens inválidos antes del controlador. */
    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain chain
    ) throws ServletException, IOException {
        // Authorization llega desde el navegador con el formato Bearer seguido del JWT.
        // Si no llega esa credencial, la petición continúa como anónima. Las reglas decidirán si puede acceder.
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.regionMatches(
            true,
            0,
            "Bearer",
            0,
            6
        )) {
            chain.doFilter(
                request,
                response
            );
            return;
        }
        // Un encabezado que intenta usar Bearer pero no respeta su formato no se trata como una sesión válida.
        if (!authorization.regionMatches(
            true,
            0,
            BEARER_PREFIX,
            0,
            BEARER_PREFIX.length()
        )) {
            reject(
                request,
                response
            );
            return;
        }

        // Se retira el prefijo para verificar el JWT completo con la clave del servidor.
        // La validación comprueba firma, vencimiento y formato del identificador. No consulta todavía la cuenta.
        String token = authorization.substring(BEARER_PREFIX.length()).trim();
        if (!tokens.validateToken(token)) {
            reject(
                request,
                response
            );
            return;
        }

        // Se consulta la revocación solo después de validar firma y vencimiento.
        if (revokedTokens.isRevoked(token)) {
            reject(
                request,
                response
            );
            return;
        }

        Integer userId;
        try {
            // Se vuelve a comprobar al extraer porque puede vencer entre ambas operaciones.
            userId = Integer.valueOf(tokens.extractUserId(token));
        } catch (JwtException | IllegalArgumentException exception) {
            reject(
                request,
                response
            );
            return;
        }
        // El sujeto del JWT identifica la cuenta en users. Si fue eliminada, el token ya no da acceso.
        // La consulta también carga sus roles para usarlos aunque termine el contexto de persistencia.
        User account = users
            .findWithRolesById(userId)
            .orElse(null);
        if (account == null) {
            reject(
                request,
                response
            );
            return;
        }

        // Cada autoridad le dice a Spring qué rol puede comprobar con las reglas de SecurityConfig.
        // Se usan los roles actuales de la base de datos, no los incluidos en el JWT al iniciar sesión.
        List<SimpleGrantedAuthority> authorities = account
            .getRoles()
            .stream()
            .map(role -> new SimpleGrantedAuthority(role.getName()))
            .toList();
        // El principal es la ID de users y las credenciales quedan vacías porque el JWT ya fue comprobado.
        UsernamePasswordAuthenticationToken authentication = UsernamePasswordAuthenticationToken.authenticated(
            userId,
            null,
            authorities
        );
        // El contexto comunica la identidad y las autoridades al resto de filtros de Spring Security.
        // Pertenece a esta petición. La configuración sin estado no guarda una sesión HTTP.
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        chain.doFilter(
            request,
            response
        );
    }

    private void reject(
        HttpServletRequest request,
        HttpServletResponse response
    ) throws IOException, ServletException {
        // No se continúa hacia el controlador. El entry point prepara la respuesta 401 de la API.
        SecurityContextHolder.clearContext();
        authenticationEntryPoint.commence(
            request,
            response,
            new BadCredentialsException("Invalid or expired bearer token.")
        );
    }
}
