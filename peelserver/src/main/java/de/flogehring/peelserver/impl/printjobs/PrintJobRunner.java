package de.flogehring.peelserver.impl.printjobs;

import de.flogehring.peelserver.api.data.print.jobs.PrintJobStatus;
import de.flogehring.peelserver.impl.documenttemplates.Document;
import de.flogehring.peelserver.impl.documenttemplates.DocumentTemplateRenderService;
import de.flogehring.peelserver.impl.filestorage.StorageService;
import de.flogehring.peelserver.impl.monitoring.OperationMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVParser;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;


@Component
@RequiredArgsConstructor
@Slf4j
public class PrintJobRunner {

    public static final Pattern INTEGER = Pattern.compile("^\\d+$");
    public static final Pattern FLOAT = Pattern.compile("^\\d+\\.\\d+$");
    private final PrintJobRepository printJobRepository;
    private final StorageService storageService;
    private final DocumentTemplateRenderService documentTemplateRenderService;
    private final OperationMetrics metrics;

    @Async("printJobExecutor")
    public void run(PrintJobPersistence printJob, Document document) {
        PrintJobStatus status = printJob.getPrintJobPersistenceData().status();
        if (status != PrintJobStatus.CALCULATING) {
            log.warn("Print job {} is not in CALCULATING state, current state: {}", printJob.getId(), status);
            return;
        }
        long start = System.nanoTime();
        try (var ignored = MDC.putCloseable("jobId", printJob.getId())) {
            log.info("print_job_started");
            String outcome = "success";
            try {
                runJob(printJob, document);
            } catch (RuntimeException exception) {
                printJob.setDocumentIds(List.of());
                printJob.updateStatus(PrintJobStatus.FAILED);
                var failure = OperationMetrics.classify(exception);
                outcome = failure.outcome;
                metrics.failure("print_job", failure);
            }
            try {
                // Publish a terminal status only after storage processing and stream closing have finished.
                printJobRepository.save(printJob);
            } catch (RuntimeException exception) {
                metrics.infrastructureFailure(OperationMetrics.Failure.PRINT_STATE_WRITE_FAILED);
                metrics.failure("print_job", OperationMetrics.Failure.PRINT_STATE_WRITE_FAILED);
                return;
            }
            metrics.printFinished(outcome, start);
            log.atInfo().addKeyValue("outcome", outcome)
                    .addKeyValue("durationMs", java.time.Duration.ofNanos(System.nanoTime() - start).toMillis())
                    .addKeyValue("pdfs", printJob.getPrintJobPersistenceData().fileIds().size()).log("print_job_finished");
        }
    }

    private void runJob(PrintJobPersistence printJobPersistence, Document document) {
        String fileName = printJobPersistence.getPrintJobPersistenceData().fileName();
        if (fileName == null) {
            throw new IllegalArgumentException("Upload a CSV file before starting the print job");
        }
        storageService.processFile(
                PrintJobService.BUCKET_NAME,
                printJobPersistence.getId(),
                resource -> processCsv(resource, printJobPersistence, document)
        );
    }

    private void processCsv(InputStream resource, PrintJobPersistence printJobPersistence, Document document) {
        try (CSVParser csvParser = CsvInput.open(resource)) {
            // Process CSV records
            List<String> documentIds = new ArrayList<>();
            for (var record : csvParser) {
                Map<String, Object> context = csvParser.getHeaderNames()
                        .stream()
                        .map(header -> Map.entry(header, tryInferData(record.get(header))))
                        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)
                        );
                byte[] pdf = documentTemplateRenderService.preview(document, context).pdfData();
                String objectId = printJobPersistence.getId() + "_" + record.getRecordNumber() + ".pdf";
                storageService.uploadFile(
                        PrintJobService.BUCKET_NAME,
                        objectId,
                        new ByteArrayInputStream(pdf),
                        pdf.length,
                        "application/pdf"
                );
                documentIds.add(objectId);
            }
            printJobPersistence.setDocumentIds(documentIds);
            printJobPersistence.updateStatus(PrintJobStatus.COMPLETED);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private Object tryInferData(String s) {
        if (INTEGER.matcher(s).matches()) {
            return Integer.parseInt(s);
        } else if (FLOAT.matcher(s).matches()) {
            return Double.parseDouble(s);
        } else if (Pattern.compile("^(true|false)$", Pattern.CASE_INSENSITIVE).matcher(s).matches()) {
            return Boolean.parseBoolean(s);
        } else {
            return s;
        }
    }

}
