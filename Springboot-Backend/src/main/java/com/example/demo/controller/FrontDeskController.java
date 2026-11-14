package com.example.demo.controller;

import com.example.demo.dto.response.FrontDeskBoardDTO;
import com.example.demo.service.interfaces.FrontDeskService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/front-desk")
public class FrontDeskController {

    private final FrontDeskService service;

    public FrontDeskController(FrontDeskService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(
        summary = "Consultar el tablero del operario",
        description = "Devuelve las llegadas, los huéspedes alojados, las salidas pendientes y las habitaciones en limpieza o mantenimiento de la fecha del servidor."
    )
    public FrontDeskBoardDTO readFrontDeskBoard() {
        return service.readBoard();
    }
}
