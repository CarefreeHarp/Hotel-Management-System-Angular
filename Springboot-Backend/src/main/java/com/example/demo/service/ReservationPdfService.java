package com.example.demo.service;

import com.example.demo.dto.response.ReservationDetailDTO;
import java.io.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;
import org.springframework.stereotype.Service;

/** Comprobante con datos y precios históricos, ajuste de líneas y paginación automática. */
@Service
public class ReservationPdfService {
    public byte[] create(ReservationDetailDTO detail) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            // PDFBox distribuye esta fuente libre; incrustarla conserva tildes y evita depender del sistema operativo.
            try (InputStream fontStream = PDDocument.class.getResourceAsStream("/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")) {
                if (fontStream == null) throw new IOException("PDF font not found");
                PDFont font = PDType0Font.load(document, fontStream);
                try (Lines lines = new Lines(document, font)) {
                    var reservation = detail.reservation();
                    lines.write("COMPROBANTE DE RESERVA", 20);
                    lines.write("Código: " + reservation.getReservationCode(), 13);
                    lines.write("Cliente: " + reservation.getClientName(), 11);
                    lines.write("Llegada: " + reservation.getCheckInDate() + "   Salida: " + reservation.getCheckOutDate(), 11);
                    lines.write("Huéspedes: " + reservation.getGuestCount() + "   Noches: " + detail.nights(), 11);
                    lines.write("Habitación: " + reservation.getRoomNumber() + " - " + reservation.getRoomTypeName(), 11);
                    lines.write("Estado de la reserva: " + reservation.getStatus(), 11);
                    lines.write("Alojamiento: COP " + detail.nightlyPrice() + " por noche", 11);
                    lines.write("Servicios contratados", 14);
                    if (detail
                        .charges()
                        .isEmpty()) lines.write("Sin servicios adicionales.", 11);
                    for (var charge : detail.charges()) {
                        lines.write(charge.concept() + " x " + charge.quantity() + " - COP " + charge.subtotal(), 11);
                    }
                    if (detail.discountApplied()) {
                        lines.write("AtlanPlus+: descuento del 20 % incluido en el total final.", 11);
                    }
                    lines.write("Total contratado: COP " + detail.total(), 14);
                    lines.write("Pagado neto: COP " + detail.paidTotal(), 11);
                    lines.write("Reembolsos: COP " + detail.refundedTotal(), 11);
                    lines.write("Saldo pendiente: COP " + detail.balance(), 11);
                    lines.write("Este comprobante refleja la reserva al crearla. No acredita pagos pendientes ni sustituye una factura fiscal.", 10);
                }
            }
            document.save(bytes);
            return bytes.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not generate reservation PDF", exception);
        }
    }

    /** Distribuye texto según su ancho real; crea otra página cuando falta espacio. */
    private static class Lines implements AutoCloseable {
        private final PDDocument document;
        private final PDFont font;
        private PDPageContentStream stream;
        private float y;

        Lines(PDDocument document, PDFont font) throws IOException {
            this.document = document;
            this.font = font;
            page();
        }

        private void page() throws IOException {
            if (stream != null) stream.close();
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            y = 780;
            stream.beginText();
            stream.setFont(font, 11);
            stream.newLineAtOffset(48, 810);
            stream.showText("ATLAN SUITES - Página " + document.getNumberOfPages());
            stream.endText();
        }

        void write(String text, int size) throws IOException {
            StringBuilder line = new StringBuilder();
            // Omite controles e identifica glifos ausentes antes de dibujar para evitar PDFs corruptos.
            for (int point : text
                .codePoints()
                .toArray()) {
                String character = Character.isISOControl(point) ? " " : new String(Character.toChars(point));
                try { font.encode(character); } catch (IllegalArgumentException exception) { character = "?"; }
                if (font.getStringWidth(line + character) * size / 1000 > 495) {
                    draw(line.toString(), size);
                    line.setLength(0);
                }
                line.append(character);
            }
            if (!line.isEmpty()) draw(line.toString(), size);
            y -= 9;
        }

        private void draw(String text, int size) throws IOException {
            if (y < 55) page();
            stream.beginText();
            stream.setFont(font, size);
            stream.newLineAtOffset(48, y);
            stream.showText(text);
            stream.endText();
            y -= size + 5;
        }

        @Override public void close() throws IOException { stream.close(); }
    }
}
