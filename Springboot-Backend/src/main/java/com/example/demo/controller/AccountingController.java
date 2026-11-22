package com.example.demo.controller;

import com.example.demo.dto.response.AccountingDashboardDTO;
import com.example.demo.dto.request.AccountingReportRequestDTO;
import jakarta.validation.Valid;
import com.example.demo.service.interfaces.AccountingService;
import com.example.demo.service.AccountingPdfService;
import java.time.LocalDate;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/accounting")
public class AccountingController {
    private final AccountingService service;
    private final AccountingPdfService pdfService;

    public AccountingController(
        AccountingService service,
        AccountingPdfService pdfService
    ) {
        this.service = service;
        this.pdfService = pdfService;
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

    /** Descarga la captura del informe visible. Solo administración accede a contabilidad. */
    @PostMapping("/pdf")
    public ResponseEntity<byte[]> downloadAccountingPdf(
        @Valid @RequestBody AccountingReportRequestDTO report
    ) {
        byte[] pdf = pdfService.create(report);
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_PDF)
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment()
                    .filename("contabilidad-" + report.from() + "-" + report.to() + ".pdf")
                    .build()
                    .toString()
            )
            .body(pdf);
    }
}
