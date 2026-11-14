package com.example.demo.service;

import com.example.demo.dto.response.ReservationDetailDTO;
import org.springframework.stereotype.Service;

/** Añade el PDF a la cola dentro de la misma transacción que confirma la reserva. */
@Service
public class ReservationMailService {
    private final ReservationPdfService pdf;
    private final ClientMailService mail;

    public ReservationMailService(ReservationPdfService pdf, ClientMailService mail) {
        this.pdf = pdf;
        this.mail = mail;
    }

    public void enqueue(String email, ReservationDetailDTO detail) {
        String code = detail
            .reservation()
            .getReservationCode();
        mail.enqueue(email, "Atlan Suites - Reserva " + code,
                "Gracias por reservar en Atlan Suites. Adjuntamos el comprobante de tu reserva " + code
                        + ".\n\nEl PDF indica el estado de la reserva, el total y el saldo pendiente.",
                pdf.create(detail), "reserva-" + code + ".pdf", null);
    }
}
