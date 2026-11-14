package com.example.demo.controller;

import com.example.demo.dto.response.AccountingDashboardDTO;
import com.example.demo.service.interfaces.AccountingService;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/accounting")
public class AccountingController {
    private final AccountingService service;

    public AccountingController(AccountingService service) {
        this.service = service;
    }

    /** Consulta un período inclusivo. Spring convierte las fechas desde los parámetros de la URL. */
    @GetMapping
    public AccountingDashboardDTO readAccountingDashboard(
        @RequestParam LocalDate from,
        @RequestParam LocalDate to
    ) {
        return service.readAccountingDashboard(
            from,
            to
        );
    }
}
