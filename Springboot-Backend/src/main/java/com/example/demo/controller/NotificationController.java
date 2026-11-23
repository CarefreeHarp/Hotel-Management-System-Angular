package com.example.demo.controller;

import com.example.demo.dto.response.NotificationFeedDTO;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.security.ResourceAccessService;
import com.example.demo.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Notificaciones de la cuenta autenticada. La identidad sale del JWT, nunca de un parámetro de la petición. */
@RestController
@RequestMapping("/notifications")
public class NotificationController {
    private final NotificationService notifications;
    private final ResourceAccessService access;

    public NotificationController(NotificationService notifications, ResourceAccessService access) {
        this.notifications = notifications;
        this.access = access;
    }

    @GetMapping
    @Operation(summary = "Leer notificaciones", description = "Devuelve los 30 avisos más recientes del área indicada y cuántos siguen sin leer.")
    public NotificationFeedDTO readNotifications(
            @Parameter(description = "Area that shows the notifications: CLIENT, OPERATOR, JANITOR, LABORER or ADMIN", example = "CLIENT")
            @RequestParam NotificationAudience audience) {
        access.requireAudience(audience);
        return notifications.feed(access.currentUserId(), audience);
    }

    @PutMapping("/{id}/read")
    @Operation(summary = "Marcar una notificación como leída", description = "Solo afecta a los avisos de la cuenta autenticada.")
    public NotificationFeedDTO markRead(
            @Parameter(description = "Generated notification ID", example = "1") @PathVariable Integer id) {
        return notifications.markRead(id, access.currentUserId());
    }

    @PutMapping("/read-all")
    @Operation(summary = "Marcar todas como leídas", description = "Marca los avisos pendientes del área indicada.")
    public NotificationFeedDTO markAllRead(
            @Parameter(description = "Area whose notifications are marked as read", example = "CLIENT")
            @RequestParam NotificationAudience audience) {
        access.requireAudience(audience);
        return notifications.markAllRead(access.currentUserId(), audience);
    }
}
