package com.example.demo.dto.request;

import com.example.demo.entities.Administrator;

/**
 * Transporta solo el identificador del administrador responsable del operador.
 * La entidad creada es una referencia de entrada. El servicio resuelve el registro persistido.
 */
public record AdministratorReferenceDTO(Integer adminId) {
    public Administrator toAdministrator() {
        return Administrator
            .builder()
            .adminId(adminId)
            .build();
    }
}
