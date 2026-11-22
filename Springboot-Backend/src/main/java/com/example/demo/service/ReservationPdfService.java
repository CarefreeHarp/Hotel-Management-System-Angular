package com.example.demo.service;

import com.example.demo.dto.response.ReservationDetailDTO;
import com.example.demo.dto.response.ReservationDetailDTO.ChargeDTO;
import com.example.demo.dto.response.ReservationDetailDTO.PaymentViewDTO;
import com.example.demo.dto.response.ReservationDetailDTO.RefundViewDTO;
import com.example.demo.dto.response.ReservationDTO;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import tools.jackson.databind.JsonNode;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/** Genera el comprobante con los importes históricos recibidos de la reserva. */
@Service
public class ReservationPdfService {
    private final DocumentLanguageService languages;
    private final DecorationCalendar decorations;

    public ReservationPdfService(DocumentLanguageService languages, DecorationCalendar decorations) {
        this.languages = languages;
        this.decorations = decorations;
    }

    private static final String FONT_RESOURCE = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";

    /** Produce el PDF en memoria para adjuntarlo a la cola de correo de la reserva. */
    public byte[] create(ReservationDetailDTO detail) {
        return createDocument(detail, false, languages.currentLanguage());
    }

    /** Incluye los movimientos actuales sin modificar el comprobante enviado por correo. */
    public byte[] createDetailed(ReservationDetailDTO detail) {
        return createDocument(detail, true, languages.currentLanguage());
    }

    /** El correo usa la preferencia persistida del destinatario, incluso sin sesión activa. */
    public byte[] createForEmail(ReservationDetailDTO detail, String email) {
        return createDocument(detail, false, languages.forEmail(email));
    }

    private byte[] createDocument(
        ReservationDetailDTO detail,
        boolean detailed,
        String language
    ) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            String template = readResource("pdf/reservation.html").replace("lang=\"es\"", "lang=\"" + language + "\"");
            String styles = readResource("pdf/reservation.css");
            Map<String, String> templateValues = createTemplateValues(
                detail,
                styles,
                detailed,
                languages.translations(language),
                language
            );
            String html = fillTemplate(
                template,
                templateValues
            );

            // El motor distribuye XHTML y CSS en páginas. PDFBox escribe el resultado en memoria.
            PdfRendererBuilder builder = new PdfRendererBuilder();
            // La biblioteca solicita la fuente al generar el PDF. La función entrega el archivo cuando lo necesita.
            builder.useFont(
                () -> PDDocument.class.getResourceAsStream(FONT_RESOURCE),
                "Liberation Sans"
            );
            // Las fuentes de respaldo incluyen caracteres chinos, árabes y hebreos en el PDF.
            builder.useFont(
                () -> ReservationPdfService.class.getResourceAsStream("/pdf/fonts/DroidSansFallback.ttf"),
                "Droid Sans"
            );
            builder.useFont(
                () -> ReservationPdfService.class.getResourceAsStream("/pdf/fonts/DejaVuSans.ttf"),
                "DejaVu Sans"
            );
            builder.withHtmlContent(html, null);
            builder.toStream(output);
            builder.run();
            return output.toByteArray();
        } catch (Exception exception) {
            throw new IllegalStateException("Could not generate reservation PDF", exception);
        }
    }

    private String readResource(String path) throws IOException {
        try (InputStream input = new ClassPathResource(path).getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private Map<String, String> createTemplateValues(
        ReservationDetailDTO detail,
        String styles,
        boolean detailed,
        JsonNode translations,
        String language
    ) {
        ReservationDTO reservation = detail.reservation();
        Map<String, String> values = new HashMap<>();
        values.put("styles", styles);
        // Comprobante personal: el motivo del titular de la reserva en la fecha hotelera en que se genera.
        // El adjunto del correo ya guardado en la cola no se vuelve a generar y conserva el suyo.
        values.put("ornament", PdfOrnament.html(decorations.forClient(reservation.getClientId())));
        values.put("code", escapeXmlText(reservation.getReservationCode()));
        values.put("status", escapeXmlText(translations.path("enums").path("reservationStatus").path(String.valueOf(reservation.getStatus())).asText()));
        values.put("client", escapeXmlText(reservation.getClientName()));
        values.put("room", escapeXmlText(reservation.getRoomNumber()) + " - " + escapeXmlText(reservation.getRoomTypeName()));
        values.put("arrival", formatDate(reservation.getCheckInDate(), language));
        values.put("departure", formatDate(reservation.getCheckOutDate(), language));
        values.put("guests", escapeXmlText(reservation.getGuestCount()));
        values.put("nights", escapeXmlText(detail.nights()));
        values.put("nightly", formatAmount(detail.nightlyPrice(), language));
        values.put("charges", createChargeRows(detail, translations, language));
        values.put("discount", detail.discountApplied()
            ? "<p class=\"note\">" + escapeXmlText(translations.path("atlanPlus").path("discountLabel").asText()) + "</p>"
            : "");
        values.put("total", formatAmount(detail.total(), language));
        values.put("paid", formatAmount(detail.paidTotal(), language));
        values.put("refunded", formatAmount(detail.refundedTotal(), language));
        values.put("balance", formatAmount(detail.balance(), language));
        JsonNode content = translations.path("reservationContent");
        JsonNode finance = translations.path("reservationFinance");
        JsonNode fields = translations.path("reservations").path("fields");
        values.put("heading", escapeXmlText(content.path("eyebrow").asText()));
        values.put("tcaption", "ATLAN SUITES");
        values.put("teyebrow", escapeXmlText(content.path("eyebrow").asText()));
        values.put("tintro", escapeXmlText(content.path("stay").asText()));
        values.put("tcode", escapeXmlText(content.path("bookingNumber").asText()));
        values.put("tstatus", escapeXmlText(translations.path("accounting").path("status").path("title").asText()));
        values.put("tstay", escapeXmlText(content.path("stay").asText()));
        values.put("tclient", escapeXmlText(fields.path("guest").asText()));
        values.put("troom", escapeXmlText(fields.path("room").asText()));
        values.put("tarrival", escapeXmlText(content.path("checkIn").asText()));
        values.put("tdeparture", escapeXmlText(content.path("checkOut").asText()));
        values.put("tguests", escapeXmlText(content.path("guests").asText()));
        values.put("tduration", escapeXmlText(content.path("duration").asText()));
        values.put("tnights", escapeXmlText(translations.path("accounting").path("stays").path("nights").asText()));
        values.put("tdetails", escapeXmlText(finance.path("priceDetails").asText()));
        values.put("tconcept", escapeXmlText(translations.path("accounting").path("services").path("concept").asText()));
        values.put("tamount", escapeXmlText(translations.path("accounting").path("services").path("value").asText()));
        values.put("tnightly", escapeXmlText(content.path("nightlyRate").asText()));
        values.put("ttotal", escapeXmlText(finance.path("total").asText()));
        values.put("tpaid", escapeXmlText(finance.path("netPaid").asText()));
        values.put("trefunded", escapeXmlText(finance.path("refunded").asText()));
        values.put("tbalance", escapeXmlText(finance.path("balance").asText()));
        values.put("movements", detailed ? createMovementDetails(detail, translations, language) : "");
        return values;
    }

    // Se incluyen los movimientos registrados, sin datos transitorios de la tarjeta.
    private String createMovementDetails(
        ReservationDetailDTO detail,
        JsonNode translations,
        String language
    ) {
        JsonNode finance = translations.path("reservationFinance");
        JsonNode reservation = translations.path("reservationContent");
        JsonNode enums = translations.path("enums");
        StringBuilder content = new StringBuilder();
        content.append("<h2>").append(escapeXmlText(reservation.path("roomDetails").asText())).append("</h2><p>")
            .append(escapeXmlText(reservation.path("bookingDate").asText())).append(": ")
            .append(formatDateTime(detail.createdAt(), language))
            .append(" · ").append(escapeXmlText(reservation.path("floor").asText())).append(": ")
            .append(escapeXmlText(detail.roomFloor()))
            .append(" · ").append(escapeXmlText(reservation.path("maxCapacity").asText())).append(": ")
            .append(escapeXmlText(detail.maxCapacity()))
            .append(" · ").append(escapeXmlText(translations.path("documentMail").path("subtotal").asText())).append(": COP ")
            .append(formatAmount(detail.subtotal(), language))
            .append("</p><h2>").append(escapeXmlText(finance.path("paymentsTitle").asText())).append("</h2><table class=\"charges\"><tbody>");
        if (detail.payments().isEmpty()) {
            content.append("<tr><td>").append(escapeXmlText(finance.path("noPayments").asText())).append("</td></tr>");
        }
        for (PaymentViewDTO payment : detail.payments()) {
            content.append("<tr><td>")
                .append(formatDateTime(payment.paidAt(), language))
                .append(" · ").append(enumText(enums, "paymentMethod", payment.paymentMethod()))
                .append(" · ").append(enumText(enums, "paymentStatus", payment.status()))
                .append(" · ").append(operatorText(finance, payment.operatorName()))
                .append("</td><td class=\"right\">COP ")
                .append(formatAmount(payment.amount(), language))
                .append("</td></tr>");
        }
        content.append("</tbody></table><h2>").append(escapeXmlText(finance.path("refundsTitle").asText())).append("</h2><table class=\"charges\"><tbody>");
        if (detail.refunds().isEmpty()) {
            content.append("<tr><td>").append(escapeXmlText(finance.path("none").asText())).append("</td></tr>");
        }
        for (RefundViewDTO refund : detail.refunds()) {
            content.append("<tr><td>")
                .append(formatDateTime(refund.refundedAt(), language))
                .append(" · ").append(enumText(enums, "paymentMethod", refund.refundMethod()))
                .append(" · ").append(enumText(enums, "paymentStatus", refund.status()))
                .append(" · ").append(enumText(enums, "refundReason", refund.reason()))
                .append(" · ").append(operatorText(finance, refund.operatorName()))
                .append(" · ").append(escapeXmlText(refund.notes()))
                .append("</td><td class=\"right\">COP ")
                .append(formatAmount(refund.amount(), language))
                .append("</td></tr>");
        }
        return content.append("</tbody></table>").toString();
    }

    private String createChargeRows(ReservationDetailDTO detail, JsonNode translations, String language) {
        if (detail.charges().isEmpty()) {
            return "<tr><td colspan=\"2\">" + escapeXmlText(translations.path("reservationFinance").path("noServices").asText()) + "</td></tr>";
        }
        StringBuilder rows = new StringBuilder();
        for (ChargeDTO charge : detail.charges()) {
            rows.append("<tr><td>")
                .append(escapeXmlText(charge.concept()))
                .append(" x ")
                .append(escapeXmlText(charge.quantity()))
                .append("</td><td class=\"right\">COP ")
                .append(formatAmount(charge.subtotal(), language))
                .append("</td></tr>");
        }
        return rows.toString();
    }

    private String formatAmount(BigDecimal amount, String language) {
        if (amount == null) return "—";
        return escapeXmlText(NumberFormat.getNumberInstance(Locale.forLanguageTag(language)).format(amount));
    }

    private String formatDate(LocalDate date, String language) {
        if (date == null) return "—";
        return escapeXmlText(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withLocale(Locale.forLanguageTag(language)).format(date));
    }

    private String formatDateTime(LocalDateTime date, String language) {
        if (date == null) return "—";
        return escapeXmlText(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(Locale.forLanguageTag(language)).format(date));
    }

    private String enumText(JsonNode enums, String category, String value) {
        String translated = enums.path(category).path(value == null ? "" : value).asText();
        return escapeXmlText(translated.isEmpty() ? value : translated);
    }

    private String operatorText(JsonNode finance, String name) {
        return escapeXmlText("Client self-service".equals(name) ? finance.path("selfService").asText() : name);
    }

    // Solo se buscan marcadores en la plantilla original. Los valores insertados no se vuelven a interpretar.
    private String fillTemplate(
        String template,
        Map<String, String> values
    ) {
        StringBuilder result = new StringBuilder();
        int position = 0;

        while (position < template.length()) {
            int start = template.indexOf("{{", position);
            if (start == -1) {
                result.append(template.substring(position));
                break;
            }

            int end = template.indexOf("}}", start + 2);
            if (end == -1) {
                result.append(template.substring(position));
                break;
            }

            String name = template.substring(start + 2, end);
            if (!isPlaceholderName(name)) {
                // El texto que no tiene un nombre válido permanece igual que en la plantilla.
                result.append(template, position, start + 2);
                position = start + 2;
                continue;
            }

            String value = values.get(name);
            if (value == null) {
                throw new IllegalStateException("Unknown reservation PDF placeholder");
            }
            result.append(template, position, start);
            result.append(value);
            position = end + 2;
        }
        return result.toString();
    }

    // Los marcadores solo admiten letras minúsculas, como los de la plantilla original.
    private boolean isPlaceholderName(String name) {
        if (name.isEmpty()) {
            return false;
        }
        for (int index = 0; index < name.length(); index++) {
            char character = name.charAt(index);
            if (character < 'a' || character > 'z') {
                return false;
            }
        }
        return true;
    }

    // Evita que los datos del cliente se interpreten como XHTML y omite caracteres inválidos en XML.
    private String escapeXmlText(Object value) {
        String text = value == null ? "—" : value.toString();
        StringBuilder valid = new StringBuilder();
        text.codePoints().filter(this::isValidXmlCharacter).forEach(valid::appendCodePoint);
        return PdfText.escape(valid.toString());
    }

    // XML acepta saltos y tabuladores, pero excluye la mayoría de controles y sustitutos aislados.
    private boolean isValidXmlCharacter(int character) {
        return character == 9 || character == 10 || character == 13
            || (character >= 32 && character <= 0xD7FF)
            || (character >= 0xE000 && character <= 0xFFFD)
            || (character >= 0x10000 && character <= 0x10FFFF);
    }
}
