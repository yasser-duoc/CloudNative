package com.digitalfix.report.service;

import com.digitalfix.report.domain.WorkOrderEvent;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;

@Service
public class PdfReportService {

    private final Path reportsDirectory;

    public PdfReportService(@Value("${digitalfix.reports.directory:reports}") String reportsDirectory) {
        this.reportsDirectory = Path.of(reportsDirectory);
    }

    public Path generate(WorkOrderEvent event) {
        try {
            Files.createDirectories(reportsDirectory);
            Path output = reportPath(event.workOrderId());
            try (PDDocument document = new PDDocument()) {
                PDPage page = new PDPage(PDRectangle.LETTER);
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    writeLine(content, new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD),
                            18, 50, 740, "DigitalFix - Informe de orden #" + event.workOrderId());
                    writeLine(content, new PDType1Font(Standard14Fonts.FontName.HELVETICA),
                            12, 50, 700, "Cliente: " + printable(event.customerName()));
                    writeLine(content, new PDType1Font(Standard14Fonts.FontName.HELVETICA),
                            12, 50, 678, "Estado: " + printable(event.status()));
                    writeLine(content, new PDType1Font(Standard14Fonts.FontName.HELVETICA),
                            12, 50, 656, "Tecnico: " + printable(event.actor()));
                    writeLine(content, new PDType1Font(Standard14Fonts.FontName.HELVETICA),
                            12, 50, 634, "Fecha: " + event.timestamp());
                    writeLine(content, new PDType1Font(Standard14Fonts.FontName.HELVETICA),
                            12, 50, 590, "Evento: " + printable(event.eventType()));
                }
                document.save(output.toFile());
            }
            return output;
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "No fue posible generar el informe PDF para la orden " + event.workOrderId(), ex);
        }
    }

    public Path reportPath(Long workOrderId) {
        return reportsDirectory.resolve("work-order-" + workOrderId + ".pdf");
    }

    private void writeLine(PDPageContentStream content, PDType1Font font,
                           int fontSize, int x, int y, String text) throws IOException {
        content.beginText();
        content.setFont(font, fontSize);
        content.newLineAtOffset(x, y);
        content.showText(text);
        content.endText();
    }

    private String printable(String value) {
        if (value == null || value.isBlank()) {
            return "-";
        }
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^\\x20-\\x7E]", "?");
    }
}
