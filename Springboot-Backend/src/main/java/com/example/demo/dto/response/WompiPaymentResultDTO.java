package com.example.demo.dto.response;

import com.example.demo.entities.WompiPayment.Status;

public record WompiPaymentResultDTO(
    String reference,
    Status status,
    Integer reservationId
) {}
