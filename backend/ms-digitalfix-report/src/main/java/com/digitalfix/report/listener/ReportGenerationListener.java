package com.digitalfix.report.listener;

import com.digitalfix.report.domain.WorkOrderEvent;
import com.digitalfix.report.service.PdfReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class ReportGenerationListener {

    public static final String REPORT_QUEUE = "q.cmd.report";

    private static final Logger log = LoggerFactory.getLogger(ReportGenerationListener.class);

    private final PdfReportService pdfReportService;

    public ReportGenerationListener(PdfReportService pdfReportService) {
        this.pdfReportService = pdfReportService;
    }

    @RabbitListener(queues = REPORT_QUEUE)
    public void generate(WorkOrderEvent event) {
        if (event == null || event.workOrderId() == null || event.eventId() == null
                || event.eventId().isBlank()) {
            throw new InvalidEventException("El comando de reporte requiere eventId y workOrderId");
        }
        var path = pdfReportService.generate(event);
        log.info("Informe PDF generado para la orden {} en {}", event.workOrderId(), path);
    }
}
