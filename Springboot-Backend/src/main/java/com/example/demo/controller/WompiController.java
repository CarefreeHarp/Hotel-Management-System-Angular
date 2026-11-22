package com.example.demo.controller;

import com.example.demo.dto.request.WompiAmountRequestDTO;
import com.example.demo.dto.request.WompiBookingRequestDTO;
import com.example.demo.dto.request.WompiSubscriptionRequestDTO;
import com.example.demo.dto.request.WompiTransactionRequestDTO;
import com.example.demo.dto.response.WompiCardConfigDTO;
import com.example.demo.dto.response.WompiCheckoutDTO;
import com.example.demo.dto.response.WompiPaymentResultDTO;
import com.example.demo.entities.WompiPayment.Kind;
import com.example.demo.security.ResourceAccessService;
import com.example.demo.service.WompiGateway;
import com.example.demo.service.WompiPaymentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/wompi")
public class WompiController {
    private final ResourceAccessService access;
    private final WompiPaymentService payments;
    private final WompiGateway gateway;

    public WompiController(
        ResourceAccessService access,
        WompiPaymentService payments,
        WompiGateway gateway
    ) {
        this.access = access;
        this.payments = payments;
        this.gateway = gateway;
    }

    @PostMapping("/booking")
    public WompiCheckoutDTO startBookingCheckout(@Valid @RequestBody WompiBookingRequestDTO request) {
        access.requireOwnClient(request.stay().client().clientId());
        return payments.startBookingCheckout(request);
    }

    @PostMapping("/reservations/{id}")
    public WompiCheckoutDTO startBalanceCheckout(
        @PathVariable Integer id,
        @RequestParam Integer clientId,
        @Valid @RequestBody WompiAmountRequestDTO request
    ) {
        access.requireOwnReservation(id, clientId);
        return payments.startBalanceCheckout(
            id,
            clientId,
            request.amount()
        );
    }

    @GetMapping("/card-config")
    public WompiCardConfigDTO readCardConfiguration(@RequestParam Integer clientId) {
        access.requireOwnClient(clientId);
        return gateway.readCardConfiguration();
    }

    @PostMapping("/subscriptions")
    public WompiPaymentResultDTO startSubscription(
        @RequestParam Integer clientId,
        @Valid @RequestBody WompiSubscriptionRequestDTO request
    ) {
        access.requireOwnClient(clientId);
        return payments.startSubscriptionPayment(
            clientId,
            Kind.SUBSCRIBE,
            request
        );
    }

    @PostMapping("/subscriptions/settlement")
    public WompiPaymentResultDTO settleSubscription(
        @RequestParam Integer clientId,
        @Valid @RequestBody WompiSubscriptionRequestDTO request
    ) {
        access.requireOwnClient(clientId);
        return payments.startSubscriptionPayment(
            clientId,
            Kind.SETTLE,
            request
        );
    }

    @GetMapping("/payments/{reference}")
    public WompiPaymentResultDTO readPayment(
        @PathVariable String reference,
        @RequestParam Integer clientId
    ) {
        access.requireOwnClient(clientId);
        return payments.readPayment(
            clientId,
            reference
        );
    }

    @PostMapping("/payments/{reference}/verify")
    public WompiPaymentResultDTO verifyReturnedPayment(
        @PathVariable String reference,
        @RequestParam Integer clientId,
        @Valid @RequestBody WompiTransactionRequestDTO request
    ) {
        access.requireOwnClient(clientId);
        return payments.verifyReturnedPayment(
            clientId,
            reference,
            request.transactionId()
        );
    }

    // Wompi se autentica con la firma del evento. El cuerpo conserva los campos dinámicos que deben verificarse.
    @PostMapping("/events")
    public void receiveWompiEvent(@RequestBody JsonNode event) {
        payments.receiveEvent(event);
    }
}
