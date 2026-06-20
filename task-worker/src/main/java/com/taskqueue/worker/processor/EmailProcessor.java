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
 * EmailProcessor - Email Sending Simulation
 *
 * 💡 PROCESSOR PATTERN:
 * Consumer (RabbitListener) aur actual processing logic alag rakhna
 * best practice hai. Processor unit-testable hai, consumer nahi.
 *
 * 💡 SIMULATION:
 * Real SMTP/SES calls nahi kar rahe (credentials nahi hain).
 * Thread.sleep se real processing time simulate karte hain.
 * Production mein: JavaMailSender ya AWS SES SDK use hota.
 *
 * 💡 RANDOM FAILURE:
 * 20% chance se fail karta hai - retry mechanism test ke liye.
 * Production mein yeh remove karo.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class EmailProcessor {

    private final ObjectMapper objectMapper;

    @Value("${worker.processing.email-delay-ms:3000}")
    private long emailDelayMs;

    private final Random random = new Random();

    /**
     * Email task process karo
     * @return processing result message
     * @throws Exception if processing fails (triggers retry)
     */
    public String process(TaskMessage taskMessage) throws Exception {
        log.info("📧 Processing EMAIL task [ID: {}] [Correlation: {}]",
                taskMessage.getTaskId(), taskMessage.getCorrelationId());

        // Payload parse karo
        Map<String, Object> emailData = parsePayload(taskMessage.getPayload());

        String recipient = (String) emailData.getOrDefault("to", "unknown@example.com");
        String subject   = (String) emailData.getOrDefault("subject", "No Subject");

        log.debug("  → Recipient: {}", recipient);
        log.debug("  → Subject:   {}", subject);

        // Simulate email sending delay (SMTP server call)
        log.info("  → Connecting to SMTP server...");
        Thread.sleep(emailDelayMs);

        // Simulate occasional failures (20% failure rate for testing)
        if (shouldSimulateFailure()) {
            throw new RuntimeException("SMTP connection timeout - server not responding");
        }

        // Simulate email sent
        log.info("  → ✅ Email sent successfully to: {}", recipient);

        return String.format("Email sent to %s | Subject: %s", recipient, subject);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parsePayload(String payload) {
        try {
            return objectMapper.readValue(payload, Map.class);
        } catch (Exception e) {
            log.warn("Could not parse email payload, using defaults: {}", e.getMessage());
            return Map.of();
        }
    }

    private boolean shouldSimulateFailure() {
        // 20% failure rate for testing retry mechanism
        // REMOVE IN PRODUCTION
        return random.nextInt(100) < 20;
    }
}