package com.example.demo.service.interfaces;

import com.example.demo.dto.response.PanelCountsDTO;

/** Contrato de negocio. Los controladores REST no acceden a repositorios. */
public interface PanelService {
    PanelCountsDTO countRecords();
}
