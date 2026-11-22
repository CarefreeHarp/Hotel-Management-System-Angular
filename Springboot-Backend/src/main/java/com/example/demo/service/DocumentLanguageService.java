package com.example.demo.service;

import com.example.demo.repository.UserRepository;
import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Resuelve textos del documento con la preferencia persistida de la cuenta. */
@Service
public class DocumentLanguageService {
    private static final Set<String> LANGUAGES = Set.of("en", "es", "fr", "pt", "zh", "ru", "ar", "he");
    private final UserRepository users;
    private final ObjectMapper mapper;

    public DocumentLanguageService(UserRepository users, ObjectMapper mapper) {
        this.users = users;
        this.mapper = mapper;
    }

    /** El principal procede del filtro JWT. Nunca se confía en un idioma enviado por el navegador. */
    public String currentLanguage() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Integer id)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        return users.findById(id)
            .map(user -> supported(user.getPreferredLanguage()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required."));
    }

    public String forEmail(String email) {
        return users.findByEmailIgnoreCase(email)
            .map(user -> supported(user.getPreferredLanguage()))
            .orElse("en");
    }

    public JsonNode translations(String language) {
        try (InputStream input = new ClassPathResource("i18n/" + supported(language) + ".json").getInputStream()) {
            return mapper.readTree(input);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot load document translations", exception);
        }
    }

    private String supported(String language) {
        return language != null && LANGUAGES.contains(language) ? language : "en";
    }
}
