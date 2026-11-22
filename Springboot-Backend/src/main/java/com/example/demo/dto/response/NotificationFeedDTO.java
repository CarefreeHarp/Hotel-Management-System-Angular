package com.example.demo.dto.response;

import java.util.List;

/** Contador de pendientes del área y sus avisos más recientes, del más nuevo al más antiguo. */
public record NotificationFeedDTO(
    long unread,
    List<NotificationDTO> notifications
) { }
