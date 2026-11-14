package com.example.demo.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Verifica tokens con certificados públicos de Google. Nunca confía en el correo enviado por el navegador. */
@Component
public class GoogleTokenVerifier {
    private final String clientId;
    private final GoogleIdTokenVerifier verifier;

    public GoogleTokenVerifier(@Value("${google.client-id:}") String clientId) {
        this.clientId = clientId;
        // La biblioteca reutiliza los certificados y valida firma, emisor, audiencia y vencimiento.
        this.verifier = new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), GsonFactory.getDefaultInstance())
                .setAudience(List.of(clientId))
            .build();
    }

    /** Solo expone al frontend el identificador público. No hace falta un secreto OAuth en este flujo. */
    public String clientId() {
        return clientId;
    }

    public GoogleIdToken.Payload verify(String credential) {
        if (clientId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not configured.");
        }
        if (credential == null || credential.isBlank() || credential.length() > 10000) {
            throw unauthorized();
        }
        // La biblioteca consulta las claves públicas de Google y comprueba firma, emisor, audiencia y vencimiento.
        // Solo después de esa verificación se leen los datos de identidad contenidos en el token.
        try {
            GoogleIdToken token = verifier.verify(credential);
            // El correo debe estar verificado y el token debe identificar una cuenta concreta.
            if (token == null || !Boolean
                .TRUE
                .equals(token
                .getPayload()
                .getEmailVerified())
                    || token
                        .getPayload()
                        .getSubject() == null || token
                        .getPayload()
                        .getEmail() == null) {
                throw unauthorized();
            }
            return token.getPayload();
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw unauthorized();
        } catch (IOException exception) {
            // Una caída de Google se informa como indisponibilidad, no como una contraseña incorrecta.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google verification is unavailable.");
        }
    }

    private ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired Google credential.");
    }
}
