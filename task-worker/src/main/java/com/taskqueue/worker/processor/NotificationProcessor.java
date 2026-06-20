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
 * NotificationProcessor - Push Notification Simulation
 * Fastest processor - notifications should be near real-time
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class NotificationProcessor {

    private final ObjectMapper objectMapper;

    @Value("${worker.processing.notification-delay-ms:1000}")
    private long notificationDelayMs;

    private final Random random = new Random();

    public String process(TaskMessage taskMessage) throws Exception {
        log.info("🔔 Processing NOTIFICATION task [ID: {}]", taskMessage.getTaskId());

        Map<String, Object> notifData = parsePayload(taskMessage.getPayload());

        String userId  = (String) notifData.getOrDefault("userId", "unknown");
        String channel = (String) notifData.getOrDefault("channel", "PUSH");
        String message = (String) notifData.getOrDefault("message", "You have a notification");

        log.debug("  → User:    {}", userId);
        log.debug("  → Channel: {}", channel);
        log.debug("  → Message: {}", message);

        // Simulate push notification API call (FCM/APNS)
        Thread.sleep(notificationDelayMs);

        // 5% failure rate - most reliable
        if (shouldSimulateFailure()) {
            throw new RuntimeException("FCM service unavailable");
        }

        log.info("  → ✅ Notification sent to user: {} via {}", userId, channel);

        return String.format("Notification sent to user: %s | Channel: %s", userId, channel);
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
        return random.nextInt(100) < 5; // 5% failure rate
    }
}