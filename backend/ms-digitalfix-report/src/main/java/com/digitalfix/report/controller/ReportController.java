package com.digitalfix.report.controller;

import com.digitalfix.report.domain.KpiMetric;
import com.digitalfix.report.service.PdfReportService;
import com.digitalfix.report.service.ReportService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/report")
public class ReportController {

    private final ReportService reportService;
    private final PdfReportService pdfReportService;

    public ReportController(ReportService reportService, PdfReportService pdfReportService) {
        this.reportService = reportService;
        this.pdfReportService = pdfReportService;
    }

    @GetMapping("/kpis")
    public Map<String, Long> summary() {
        return reportService.summary();
    }

    @GetMapping("/kpis/raw")
    public List<KpiMetric> raw() {
        return reportService.findAll();
    }

    @GetMapping("/workorders/{id}/pdf")
    public ResponseEntity<Resource> pdf(@PathVariable Long id) {
        var path = pdfReportService.reportPath(id);
        if (!java.nio.file.Files.isRegularFile(path)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "PDF report not found for work order " + id);
        }
        Resource resource = new FileSystemResource(path);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"work-order-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(resource);
    }
}
