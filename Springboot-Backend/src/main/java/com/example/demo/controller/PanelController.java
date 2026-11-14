package com.example.demo.controller;

import com.example.demo.service.interfaces.PanelService;
import io.swagger.v3.oas.annotations.Operation;
import com.example.demo.dto.response.PanelCountsDTO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/panel")
public class PanelController {

    private final PanelService service;

    public PanelController(PanelService service) {
        this.service = service;
    }

    @GetMapping("/counts")
    @Operation(
        summary = "Contar registros del panel",
        description = "Devuelve cuántos registros hay de cada módulo sin enviar los registros."
    )
    public PanelCountsDTO countRecords() {
        return service.countRecords();
    }
}
