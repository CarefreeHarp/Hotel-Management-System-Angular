package com.example.demo.dto.request;

import com.example.demo.entities.Service;

/**
 * Transporta únicamente el identificador de un servicio seleccionado.
 * La entidad creada no modifica el catálogo. El servicio resuelve y valida los registros necesarios.
 */
public record ServiceReferenceDTO(Integer serviceId) {
    public Service toService() {
        return Service
            .builder()
            .serviceId(serviceId)
            .build();
    }
}
