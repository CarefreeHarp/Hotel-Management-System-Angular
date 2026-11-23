package com.example.demo.entities.enums;

/**
 * Área de la interfaz donde se muestra una notificación. Cada valor coincide con el
 * nombre del rol que la recibe, así una cuenta con varios perfiles ve en cada área solo las suyas.
 */
public enum NotificationAudience {
    CLIENT,
    OPERATOR,
    JANITOR,
    LABORER,
    ADMIN
}
