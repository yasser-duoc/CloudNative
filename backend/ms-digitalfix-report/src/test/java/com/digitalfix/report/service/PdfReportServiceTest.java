package com.digitalfix.report.service;

import com.digitalfix.report.domain.WorkOrderEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PdfReportServiceTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void generatesPdfForClosedWorkOrder() throws Exception {
        PdfReportService service = new PdfReportService(temporaryDirectory.toString());
        WorkOrderEvent event = new WorkOrderEvent(
                "event-1", "WORK_ORDER_CLOSED", 14L, "CERRADA",
                "Cliente Prueba", null, "tecnico", Instant.parse("2026-01-01T10:00:00Z"));

        Path report = service.generate(event);

        assertThat(report).isEqualTo(temporaryDirectory.resolve("work-order-14.pdf"));
        assertThat(Files.readString(report, StandardCharsets.ISO_8859_1)).startsWith("%PDF-");
    }
}
