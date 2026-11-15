package com.example.demo.service;

import com.example.demo.dto.response.ReservationDetailDTO;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/** Añade el PDF a la cola dentro de la misma transacción que confirma la reserva. */
@Service
public class ReservationMailService {
    private final ReservationPdfService pdf;
    private final ClientMailService mail;
    private final DocumentLanguageService languages;

    public ReservationMailService(ReservationPdfService pdf, ClientMailService mail, DocumentLanguageService languages) {
        this.pdf = pdf;
        this.mail = mail;
        this.languages = languages;
    }

    public void enqueue(String email, ReservationDetailDTO detail) {
        String code = detail
            .reservation()
            .getReservationCode();
        JsonNode message = languages.translations(languages.forEmail(email)).path("documentMail");
        mail.enqueue(
            email,
            "Atlan Suites - " + message.path("reservationSubject").asText() + " " + code,
            message.path("reservationBody").asText(),
            pdf.createForEmail(detail, email),
            "reserva-" + code + ".pdf",
            null
        );
    }
}
