package com.taskqueue.worker.processor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskqueue.worker.dto.TaskMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Random;

/**
 * ReportProcessor - Report Generation Simulation
 *
 * Reports typically take longest to process.
 * Simulate: data fetching, computation, PDF generation.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class ReportProcessor {

    private final ObjectMapper objectMapper;

    @Value("${worker.processing.report-delay-ms:5000}")
    private long reportDelayMs;

    private final Random random = new Random();

    public String process(TaskMessage taskMessage) throws Exception {
        log.info("📊 Processing REPORT task [ID: {}]", taskMessage.getTaskId());

        Map<String, Object> reportData = parsePayload(taskMessage.getPayload());

        String reportType = (String) reportData.getOrDefault("reportType", "GENERIC");
        String requestedBy = (String) reportData.getOrDefault("requestedBy", "system");

        log.debug("  → Report Type:   {}", reportType);
        log.debug("  → Requested by:  {}", requestedBy);

        // Phase 1: Data Fetching
        log.info("  → [1/3] Fetching data from DB...");
        Thread.sleep(reportDelayMs / 3);

        // Phase 2: Processing / Computation
        log.info("  → [2/3] Computing report metrics...");
        Thread.sleep(reportDelayMs / 3);

        // Phase 3: PDF Generation
        log.info("  → [3/3] Generating PDF...");
        Thread.sleep(reportDelayMs / 3);

        // Simulate failures (10% - reports more reliable)
        if (shouldSimulateFailure()) {
            throw new RuntimeException("Out of memory during PDF generation");
        }

        String reportPath = String.format("/reports/%s_%d.pdf",
                reportType.toLowerCase(), taskMessage.getTaskId());

        log.info("  → ✅ Report generated: {}", reportPath);

        return String.format("Report generated: %s | Type: %s | By: %s",
                reportPath, reportType, requestedBy);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parsePayload(String payload) {
        try {
            return objectMapper.readValue(payload, Map.class);
        } catch (Exception e) {
            return Map.of();
        }
    }

    private boolean shouldSimulateFailure() {
        return random.nextInt(100) < 10; // 10% failure rate
    }
}