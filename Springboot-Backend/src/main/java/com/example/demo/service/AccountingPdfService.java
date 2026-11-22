package com.example.demo.service;

import com.example.demo.dto.request.AccountingReportRequestDTO;
import java.util.Base64;
import tools.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/** Genera un informe con los mismos agregados del período consultado en contabilidad. */
@Service
public class AccountingPdfService {
    private final DocumentLanguageService languages;
    private final DecorationCalendar decorations;

    public AccountingPdfService(DocumentLanguageService languages, DecorationCalendar decorations) {
        this.languages = languages;
        this.decorations = decorations;
    }

    private static final String FONT = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";

    /** Construye el PDF en memoria a partir de los datos ya calculados para el período. */
    public byte[] create(AccountingReportRequestDTO dashboard) {
        if (dashboard.from().isAfter(dashboard.to())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid accounting period");
        }
        List<String> images = validateCharts(dashboard.charts());
        String language = languages.currentLanguage();
        JsonNode translations = languages.translations(language).path("accounting");
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            String html = readResource("pdf/accounting.html").replace("lang=\"es\"", "lang=\"" + language + "\"");
            html = html.replace("{{styles}}", readResource("pdf/accounting.css"));
            // El informe no es personal: solo lleva la festividad pública del día en que se genera.
            html = html.replace("{{ornament}}", PdfOrnament.html(decorations.publicToday()));
            html = html.replace("{{taccounting}}", text(translations.path("title").asText()));
            html = html.replace("{{tperiod}}", text(translations.path("period").asText()));
            html = html.replace("{{tsummary}}", text(translations.path("overview").path("label").asText()));
            html = html.replace("{{tpayments}}", text(translations.path("overview").path("payments").asText()));
            html = html.replace("{{trefunds}}", text(translations.path("overview").path("refunds").asText()));
            html = html.replace("{{treservationpayments}}", text(translations.path("overview").path("reservationPayments").asText()));
            html = html.replace("{{tsubscriptionpayments}}", text(translations.path("overview").path("subscriptionPayments").asText()));
            html = html.replace("{{tnet}}", text(translations.path("overview").path("net").asText()));
            html = html.replace("{{toutstanding}}", text(translations.path("overview").path("outstanding").asText()));
            html = html.replace("{{tstays}}", text(translations.path("stays").path("title").asText()));
            html = html.replace("{{tnights}}", text(translations.path("stays").path("averageStay").asText()));
            html = html.replace("{{tguests}}", text(translations.path("stays").path("averageGuests").asText()));
            html = html.replace("{{ttrend}}", text(translations.path("trend").path("title").asText()));
            html = html.replace("{{tstatus}}", text(translations.path("status").path("title").asText()));
            html = html.replace("{{trooms}}", text(translations.path("roomTypes").path("title").asText()));
            html = html.replace("{{tservices}}", text(translations.path("services").path("title").asText()));
            DateTimeFormatter date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(Locale.forLanguageTag(language));
            html = html.replace("{{period}}", text(date.format(dashboard.from())) + " — " + text(date.format(dashboard.to())));
            html = html.replace("{{payments}}", money(dashboard.financial().payments(), language));
            html = html.replace("{{refunds}}", money(dashboard.financial().refunds(), language));
            html = html.replace("{{net}}", money(dashboard.financial().netCollected(), language));
            html = html.replace("{{outstanding}}", money(dashboard.financial().outstanding(), language));
            html = html.replace("{{reservationPayments}}", money(dashboard.financial().reservationPayments(), language));
            html = html.replace("{{subscriptionPayments}}", money(dashboard.financial().subscriptionPayments(), language));
            html = html.replace("{{nights}}", average(dashboard.stays().averageNights(), language));
            html = html.replace("{{guests}}", average(dashboard.stays().averageGuests(), language));
            html = html.replace("{{trendChart}}", images.get(0));
            html = html.replace("{{statusChart}}", images.get(1));
            html = html.replace("{{roomChart}}", images.get(2));
            html = html.replace("{{serviceChart}}", images.get(3));

            // OpenHTMLtoPDF distribuye el HTML en páginas y PDFBox escribe el documento.
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFont(
                () -> PDDocument.class.getResourceAsStream(FONT),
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
            throw new IllegalStateException("Could not generate accounting PDF", exception);
        }
    }

    // Las imágenes vienen del navegador. Solo se admiten PNG acotados, no rutas ni SVG externos.
    private List<String> validateCharts(List<String> images) {
        for (String image : images) {
            if (!image.startsWith("data:image/png;base64,")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid chart image");
            }
            try {
                byte[] bytes = Base64.getDecoder().decode(image.substring(22));
                if (bytes.length < 24 || bytes.length > 2100000 ||
                    bytes[0] != (byte) 0x89 || bytes[1] != 0x50 || bytes[2] != 0x4e || bytes[3] != 0x47) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid chart image");
                }
                int width = ByteBuffer.wrap(bytes, 16, 4).getInt();
                int height = ByteBuffer.wrap(bytes, 20, 4).getInt();
                if (width < 1 || width > 2048 || height < 1 || height > 2048) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid chart dimensions");
                }
            } catch (IllegalArgumentException exception) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid chart image", exception);
            }
        }
        return images;
    }

    private String average(double value, String language) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.forLanguageTag(language));
        format.setMinimumFractionDigits(1);
        format.setMaximumFractionDigits(1);
        // Se redondea la representación decimal a una cifra para mantenerla coherente con el tablero.
        BigDecimal rounded = BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP);
        return format.format(rounded);
    }

    private String money(BigDecimal amount, String language) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.forLanguageTag(language));
        format.setMaximumFractionDigits(2);
        return format.format(amount);
    }

    private String text(Object value) {
        return PdfText.escape(value);
    }

    private String readResource(String path) throws IOException {
        try (InputStream input = new ClassPathResource(path).getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
