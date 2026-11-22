package com.example.demo.controller;

import com.example.demo.security.ResourceAccessService;
import com.example.demo.dto.response.SubscriptionDetailDTO;
import com.example.demo.dto.response.SubscriptionReceiptDTO;
import com.example.demo.dto.request.CardPaymentRequestDTO;
import com.example.demo.service.SubscriptionService;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/subscriptions")
public class SubscriptionController {
    private final ResourceAccessService access;
    private final SubscriptionService subscriptions;

    public SubscriptionController(
        SubscriptionService subscriptions,
        ResourceAccessService access
    ) {
        this.access = access;
        this.subscriptions = subscriptions;
    }

    @GetMapping
    public SubscriptionDetailDTO readSubscription(@RequestParam Integer clientId) {
        // El personal consulta el estado. Un cliente solo puede consultar su propia suscripción.
        access.requireClientOrStaff(clientId);
        return subscriptions.readSubscription(clientId);
    }

    @PostMapping
    public SubscriptionDetailDTO createSubscription(
        @RequestParam Integer clientId,
        @RequestBody CardPaymentRequestDTO payment
    ) {
        access.requireOwnClient(clientId);
        return subscriptions.subscribe(
            clientId,
            payment.toPayment()
        );
    }

    @PostMapping("/payments")
    public SubscriptionDetailDTO paySubscription(
        @RequestParam Integer clientId,
        @RequestBody CardPaymentRequestDTO payment
    ) {
        access.requireOwnClient(clientId);
        return subscriptions.settleSubscription(
            clientId,
            payment.toPayment()
        );
    }

    @DeleteMapping
    public void cancelSubscription(@RequestParam Integer clientId) {
        access.requireOwnClient(clientId);
        subscriptions.cancelSubscription(clientId);
    }

    @GetMapping("/history")
    public List<SubscriptionReceiptDTO> listSubscriptionHistory(@RequestParam Integer clientId) {
        access.requireOwnClient(clientId);
        return subscriptions.history(clientId);
    }
}
