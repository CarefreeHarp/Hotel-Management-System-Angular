package com.example.demo.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Límite en memoria de mensajes al asistente por visitante (cuenta o IP). Protege la cuota gratuita de
 * Gemini, que es por proyecto: un solo visitante no puede agotarla para todos. Se reinicia con el proceso.
 */
@Component
public class AssistantRateLimiter {
    static final int MAX_MESSAGES = 20;
    static final Duration WINDOW = Duration.ofMinutes(10);
    private final Map<String, Deque<Instant>> requests = new ConcurrentHashMap<>();

    public void check(String visitor) {
        Instant now = Instant.now();
        Deque<Instant> times = requests.computeIfAbsent(visitor, key -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && times
                .peekFirst()
                .isBefore(now.minus(WINDOW))) {
                times.pollFirst();
            }
            if (times.size() >= MAX_MESSAGES) {
                throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "You have sent many messages to the assistant. Please wait a few minutes."
                );
            }
            times.addLast(now);
        }
    }
}
