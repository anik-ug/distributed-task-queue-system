package com.taskqueue.worker.service;

import com.taskqueue.worker.config.RabbitMQConfig;
import com.taskqueue.worker.dto.TaskMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class TaskRetryService {

    private final RabbitTemplate rabbitTemplate;
    private final TaskStatusService taskStatusService;

    @Value("${worker.retry.initial-delay-ms:1000}")
    private long initialDelayMs;

    @Value("${worker.retry.multiplier:2.0}")
    private double multiplier;

    public boolean shouldRetry(Throwable error) {
        if (error instanceof com.taskqueue.worker.exception.TaskProcessingException taskProcessingException) {
            return taskProcessingException.isRetryable();
        }
        return true;
    }

    public boolean scheduleRetry(TaskMessage taskMessage, Throwable error, long processingTimeMs) {
        int nextAttempt = taskMessage.getNextRetryCount();
        long delayMs = calculateBackoffDelay(nextAttempt);

        try {
            taskStatusService.markAsFailed(
                    taskMessage.getTaskId(),
                    nextAttempt,
                    error.getMessage(),
                    processingTimeMs
            );

            taskStatusService.logRetryScheduled(taskMessage.getTaskId(), nextAttempt, delayMs);

            TaskMessage retryMessage = TaskMessage.builder()
                    .taskId(taskMessage.getTaskId())
                    .type(taskMessage.getType())
                    .payload(taskMessage.getPayload())
                    .priority(taskMessage.getPriority())
                    .maxRetries(taskMessage.getMaxRetries())
                    .retryCount(nextAttempt)
                    .correlationId(taskMessage.getCorrelationId())
                    .createdAt(taskMessage.getCreatedAt())
                    .scheduledAt(LocalDateTime.now().plusNanos(delayMs * 1_000_000L))
                    .metadata(buildMetadata(taskMessage, error, delayMs))
                    .build();

            rabbitTemplate.convertAndSend(
                    RabbitMQConfig.RETRY_EXCHANGE,
                    RabbitMQConfig.resolveRoutingKey(taskMessage.getType()),
                    retryMessage,
                    message -> {
                        message.getMessageProperties().setExpiration(String.valueOf(delayMs));
                        return message;
                    }
            );

            log.warn("Retry scheduled for task [id={}] attempt {}/{} after {}ms",
                    taskMessage.getTaskId(), nextAttempt, taskMessage.getMaxRetries(), delayMs);
            return true;
        } catch (Exception publishException) {
            log.error("Failed to schedule retry for task [id={}]: {}",
                    taskMessage.getTaskId(), publishException.getMessage(), publishException);
            return false;
        }
    }

    private long calculateBackoffDelay(int nextAttempt) {
        long delay = Math.round(initialDelayMs * Math.pow(multiplier, Math.max(0, nextAttempt - 1)));
        return Math.min(delay, RabbitMQConfig.MAX_DELAY_MS);
    }

    private Map<String, Object> buildMetadata(TaskMessage taskMessage, Throwable error, long delayMs) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("retryDelayMs", delayMs);
        metadata.put("errorMessage", error.getMessage());
        metadata.put("previousRetryCount", taskMessage.getRetryCount());
        return metadata;
    }
}