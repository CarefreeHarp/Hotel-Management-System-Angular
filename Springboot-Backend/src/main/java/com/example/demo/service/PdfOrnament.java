package com.example.demo.service;

import com.example.demo.entities.enums.DecorationMotif;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Base64;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;

/**
 * Ornamento de la cabecera de los PDF. Los PNG se exportan desde los mismos SVG de la web
 * (Angular-Frontend/public/images/ornaments) y viajan dentro del documento, sin rutas externas.
 */
final class PdfOrnament {
    // Cada PNG se lee una sola vez. Son pocos kB y no cambian mientras corre el proceso.
    private static final Map<DecorationMotif, String> SOURCES = new EnumMap<>(DecorationMotif.class);

    private PdfOrnament() { }

    /** Etiqueta para el extremo libre de la cabecera, o texto vacío en un día sin ornamento. */
    static String html(Optional<DecorationMotif> motif) {
        // alt vacío: es decoración y los lectores de PDF no deben anunciarla.
        return motif
            .map(value -> "<img class=\"ornament\" src=\"" + source(value) + "\" alt=\"\" />")
            .orElse("");
    }

    private static synchronized String source(DecorationMotif motif) {
        return SOURCES.computeIfAbsent(motif, PdfOrnament::read);
    }

    private static String read(DecorationMotif motif) {
        try (InputStream input = new ClassPathResource("pdf/ornaments/" + motif.fileName() + ".png").getInputStream()) {
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(input.readAllBytes());
        } catch (IOException exception) {
            throw new UncheckedIOException("Missing PDF ornament " + motif, exception);
        }
    }
}
