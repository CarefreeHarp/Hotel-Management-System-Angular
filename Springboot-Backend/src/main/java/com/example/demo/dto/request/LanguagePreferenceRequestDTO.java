package com.example.demo.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Idioma admitido por la interfaz y los documentos. */
public record LanguagePreferenceRequestDTO(
    @NotBlank @Pattern(regexp = "en|es|fr|pt|zh|ru|ar|he") String language
) { }
