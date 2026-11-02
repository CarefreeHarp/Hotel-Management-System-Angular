package com.example.demo.controller;

import com.example.demo.dto.SubscriptionDetail;
import com.example.demo.dto.SubscriptionReceipt;
import com.example.demo.entities.Payment;
import com.example.demo.service.SubscriptionService;
import java.util.List;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/subscriptions")
@CrossOrigin("http://localhost:4200")
public class SubscriptionController {
    private final SubscriptionService subscriptions;

    public SubscriptionController(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @GetMapping
    public SubscriptionDetail readSubscription(@RequestParam Integer clientId) {
        return subscriptions.readSubscription(clientId);
    }

    @PostMapping
    public SubscriptionDetail createSubscription(@RequestParam Integer clientId, @RequestBody Payment payment) {
        return subscriptions.subscribe(clientId, payment);
    }

    @PostMapping("/payments")
    public SubscriptionDetail paySubscription(@RequestParam Integer clientId, @RequestBody Payment payment) {
        return subscriptions.settleSubscription(clientId, payment);
    }

    @DeleteMapping
    public void cancelSubscription(@RequestParam Integer clientId) {
        subscriptions.cancelSubscription(clientId);
    }

    @GetMapping("/history")
    public List<SubscriptionReceipt> listSubscriptionHistory(@RequestParam Integer clientId) {
        return subscriptions.history(clientId);
    }
}
