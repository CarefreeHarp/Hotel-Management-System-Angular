package com.example.demo.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Genera y comprueba tokens firmados con una clave externa en Base64.
 * La firma protege la integridad. El contenido del JWT sigue siendo legible por
 * quien lo recibe.
 */
@Service
public class JWTGenerator {
    private static final long TOKEN_LIFETIME_SECONDS = 1200;
    private final SecretKey signingKey;
    // La marca invalida los JWT de instancias anteriores y cambia al restablecer las cuentas.
    private volatile String applicationInstance = UUID.randomUUID().toString();

    /** Invalida los tokens de esta instancia cuando se restablecen las cuentas. */
    public void invalidateSessions() {
        applicationInstance = UUID.randomUUID().toString();
    }

    /**
     * Rechaza al iniciar una clave ausente, inválida o demasiado corta para firmar
     * con HS256.
     */
    public JWTGenerator(@Value("${app.jwt.secret:}") String encodedSecret) {
        if (encodedSecret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET must contain a Base64 encoded signing key.");
        }
        // Base64 permite configurar la clave como texto. La biblioteca comprueba el
        // tamaño requerido por HS256.
        try {
            this.signingKey = Keys.hmacShaKeyFor(Base64.getDecoder().decode(encodedSecret));
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "JWT_SECRET must be valid Base64 with at least 32 bytes.",
                    exception);
        }
    }

    /** Emite un token válido durante 20 minutos con la ID de la cuenta. */
    public String generateToken(
            Integer userId) {
        // El vencimiento usa tiempo real y no depende del reloj virtual del hotel.
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(
                TOKEN_LIFETIME_SECONDS,
                ChronoUnit.SECONDS);
        // El sujeto es la ID de users. Las autoridades se consultan en la base de
        // datos.
        // HS256 firma el contenido con la clave secreta para detectar cambios no
        // autorizados.
        return Jwts
                .builder()
                .id(UUID.randomUUID().toString())
                .claim(
                        "instance",
                        applicationInstance)
                .subject(userId.toString())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(
                        signingKey,
                        Jwts.SIG.HS256)
                .compact();
    }

    // El vencimiento se extrae únicamente de un token cuya firma y fecha valida el
    // analizador.
    public Instant extractExpiration(String token) {
        return parseClaims(token)
                .getExpiration()
                .toInstant();
    }

    /**
     * Devuelve la ID incluida en el sujeto tras comprobar la firma y el
     * vencimiento.
     */
    public String extractUserId(String token) {
        return parseClaims(token)
                .getSubject();
    }

    /**
     * Comprueba la estructura, la firma, el vencimiento y que el sujeto sea una ID
     * positiva.
     * No consulta si la cuenta existe ni comprueba sus roles actuales o posibles
     * revocaciones.
     */
    public boolean validateToken(String token) {
        try {
            Claims claims = parseClaims(token);
            // El formato exige un vencimiento y una ID positiva. Esta comprobación no
            // consulta la base de datos.
            if (claims.getExpiration() == null || claims.getSubject() == null) {
                return false;
            }
            return Integer.parseInt(claims.getSubject()) > 0;
        } catch (JwtException | IllegalArgumentException exception) {
            // Una firma incorrecta, un token vencido o un sujeto inválido no identifican al
            // usuario.
            return false;
        }
    }

    // El analizador verifica la firma y rechaza tokens vencidos antes de entregar
    // sus datos.
    private Claims parseClaims(String token) {
        return Jwts
                .parser()
                .verifyWith(signingKey)
                .require(
                        "instance",
                        applicationInstance)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
