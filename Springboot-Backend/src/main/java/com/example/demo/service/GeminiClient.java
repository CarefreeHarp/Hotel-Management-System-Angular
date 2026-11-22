package com.example.demo.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/**
 * Transporte hacia la API de Gemini (generateContent). No conoce las reglas del hotel: recibe el cuerpo
 * ya armado por BookingAssistantService y devuelve la respuesta tal cual. La clave viaja en la cabecera
 * x-goog-api-key, nunca en la URL ni en los registros.
 */
@Component
public class GeminiClient {
    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);
    private final RestClient http;
    private final String apiKey;
    private final String model;

    public GeminiClient(
        // Con valores por defecto, como el resto de @Value: el perfil de pruebas no hereda la sección común.
        @Value("${app.gemini.api-key:}") String apiKey,
        @Value("${app.gemini.model:gemini-3.5-flash-lite}") String model,
        @Value("${app.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl
    ) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        // Tiempo máximo por llamada: una respuesta lenta del modelo no debe dejar la petición colgada.
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient
            .newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build());
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.http = RestClient
            .builder()
            .baseUrl(baseUrl)
            .requestFactory(factory)
            .build();
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    /** Un turno de generateContent. Cualquier fallo de Gemini (cuota, red, clave) llega como 503 al navegador. */
    public JsonNode generate(Map<String, Object> body) {
        if (!isConfigured()) {
            throw unavailable();
        }
        try {
            return http
                .post()
                .uri("/models/{model}:generateContent", model)
                .header("x-goog-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        } catch (RestClientResponseException error) {
            // Solo el estado: el cuerpo de error de Google puede repetir parte de la petición.
            log.warn("Gemini answered {}", error.getStatusCode());
            if (error.getStatusCode().value() == HttpStatus.TOO_MANY_REQUESTS.value()) {
                throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "The booking assistant has reached its usage limit. Please try again later."
                );
            }
            throw unavailable();
        } catch (RestClientException error) {
            log.warn("Gemini could not be reached: {}", error.getClass().getSimpleName());
            throw unavailable();
        }
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(
            HttpStatus.SERVICE_UNAVAILABLE,
            "The booking assistant is not available right now."
        );
    }
}
