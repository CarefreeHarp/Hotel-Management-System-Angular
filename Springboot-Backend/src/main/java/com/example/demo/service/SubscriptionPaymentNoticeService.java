package com.example.demo.service;

import com.example.demo.entities.Client;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.text.NumberFormat;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/** Prepara y encola el aviso de renovación rechazada con sus fechas de vencimiento. */
@Service
public class SubscriptionPaymentNoticeService {
    private static final String FONT = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";
    private final ClientMailService mail;
    private final DocumentLanguageService languages;
    private final DecorationCalendar decorations;

    public SubscriptionPaymentNoticeService(
        ClientMailService mail,
        DocumentLanguageService languages,
        DecorationCalendar decorations
    ) {
        this.mail = mail;
        this.languages = languages;
        this.decorations = decorations;
    }

    // El aviso se guarda en la transacción de la renovación y SMTP lo procesa después del commit.
    public void enqueueRejectedPayment(
        Client client,
        LocalDate dueDate,
        BigDecimal amount
    ) {
        String language = languages.forEmail(client.getEmail());
        JsonNode message = languages.translations(language).path("documentMail");
        // Documento personal: el motivo del titular de la suscripción en la fecha hotelera de generación.
        String ornament = PdfOrnament.html(decorations.forClient(client));
        byte[] attachment = createPdf(dueDate, amount, message, language, ornament);
        mail.enqueue(
            client.getEmail(),
            "AtlanPlus+ - " + message.path("rejectedSubject").asText(),
            message.path("rejectedBody").asText(),
            attachment,
            "atlanplus-pago-rechazado-" + dueDate + ".pdf",
            null
        );
    }

    /** Avisa de la baja automática y anima al cliente a contratar el plan de nuevo. */
    public void enqueueExpiredSubscription(Client client) {
        JsonNode message = languages.translations(languages.forEmail(client.getEmail())).path("documentMail");
        mail.enqueue(
            client.getEmail(),
            "AtlanPlus+ - " + message.path("cancelledSubject").asText(),
            message.path("cancelledBody").asText() + "\n\nAtlan Suites",
            null,
            null,
            null
        );
    }

    private byte[] createPdf(
        LocalDate dueDate,
        BigDecimal amount,
        JsonNode message,
        String language,
        String ornament
    ) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            String html = readResource("pdf/subscription-payment-rejected.html").replace("lang=\"es\"", "lang=\"" + language + "\"");
            String styles = readResource("pdf/subscription-payment-rejected.css");
            // Los valores proceden de fechas e importes del servidor, no de HTML enviado por el cliente.
            html = html.replace("{{styles}}", styles);
            html = html.replace("{{ornament}}", ornament);
            for (String key : new String[] {"notice", "failed", "rejectedIntro", "paymentDetails", "attempt", "status", "rejected", "whatToDo", "grace", "expiry"}) {
                html = html.replace("{{" + key + "}}", PdfText.escape(message.path(key).asText()));
            }
            html = html.replace("{{amountLabel}}", PdfText.escape(message.path("amount").asText()));
            html = html.replace("{{deadlineLabel}}", PdfText.escape(message.path("deadline").asText()));
            Locale locale = Locale.forLanguageTag(language);
            DateTimeFormatter dateTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(locale);
            html = html.replace("{{date}}", PdfText.escape(dueDate.atStartOfDay().format(dateTime)));
            html = html.replace("{{deadline}}", PdfText.escape(dueDate.plusDays(3).atStartOfDay().format(dateTime)));
            html = html.replace("{{amount}}", PdfText.escape(NumberFormat.getNumberInstance(locale).format(amount)));

            PdfRendererBuilder builder = new PdfRendererBuilder();
            // OpenHTMLtoPDF pide la fuente al generar el archivo y PDFBox la incorpora al documento.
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
            throw new IllegalStateException("Could not generate subscription payment notice", exception);
        }
    }

    private String readResource(String path) throws IOException {
        try (InputStream input = new ClassPathResource(path).getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
