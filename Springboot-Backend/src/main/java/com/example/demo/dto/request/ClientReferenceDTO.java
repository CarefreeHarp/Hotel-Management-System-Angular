package com.example.demo.dto.request;

import com.example.demo.entities.Client;

/**
 * Transporta solo el identificador del cliente que solicita la reserva.
 * La entidad creada es una referencia de entrada. El servicio busca y valida al cliente persistido.
 */
public record ClientReferenceDTO(Integer clientId) {
    public Client toClient() {
        return Client
            .builder()
            .clientId(clientId)
            .build();
    }
}
