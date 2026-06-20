package com.taskqueue.worker.consumer;

import com.rabbitmq.client.Channel;
import com.taskqueue.worker.config.RabbitMQConfig;
import com.taskqueue.worker.dto.TaskMessage;
import com.taskqueue.worker.processor.EmailProcessor;
import com.taskqueue.worker.service.TaskStatusService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * EmailTaskConsumer - Listens to email.queue
 *
 * 💡 HOW @RabbitListener WORKS INTERNALLY:
 * 1. Spring creates a MessageListenerContainer on startup
 * 2. Container opens a TCP channel to RabbitMQ
 * 3. Continuously polls the queue (long-polling, not busy-wait)
 * 4. Jab message aata hai, Jackson deserialize karta hai TaskMessage mein
 * 5. Method invoke hota hai
 * 6. Hum manually ack/nack karte hain
 *
 * 💡 MANUAL ACK PATTERN:
 * channel.basicAck  → "RabbitMQ, message process ho gaya, delete karo"
 * channel.basicNack → "RabbitMQ, message process nahi hua, retry karo"
 *
 * 💡 MDC (Mapped Diagnostic Context):
 * Thread-local storage for logging.
 * Every log line mein taskId aur correlationId automatically aata hai.
 * Distributed tracing ka simple form.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class EmailTaskConsumer {

    private final EmailProcessor emailProcessor;
    private final TaskStatusService taskStatusService;

    @RabbitListener(
            queues = RabbitMQConfig.EMAIL_QUEUE,
            containerFactory = "rabbitListenerContainerFactory"
    )
    public void consumeEmailTask(
            TaskMessage taskMessage,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) {

        long startTime = System.currentTimeMillis();

        // MDC set karo - sare logs mein automatically aayega
        setupMDC(taskMessage, deliveryTag);

        log.info("═══ Received EMAIL task [ID: {}] [Attempt: {}/{}] ═══",
                taskMessage.getTaskId(),
                taskMessage.getCurrentRetryCount(),
                taskMessage.getMaxRetries());

        try {
            // Step 1: DB mein PROCESSING mark karo
            taskStatusService.markAsProcessing(
                    taskMessage.getTaskId(),
                    taskMessage.getCurrentRetryCount()
            );

            // Step 2: Actual processing
            String result = emailProcessor.process(taskMessage);

            // Step 3: Success - COMPLETED mark karo
            Long processingTime = System.currentTimeMillis() - startTime;
            taskStatusService.markAsCompleted(taskMessage.getTaskId(), processingTime);

            // Step 4: ✅ ACK - RabbitMQ ko batao message done
            channel.basicAck(deliveryTag, false);

            log.info("✅ EMAIL task [ID: {}] completed in {}ms | Result: {}",
                    taskMessage.getTaskId(), processingTime, result);

        } catch (Exception e) {
            handleFailure(taskMessage, channel, deliveryTag, e, startTime);
        } finally {
            MDC.clear(); // Memory leak prevent karo
        }
    }

    /**
     * Failure handling with retry logic
     *
     * 💡 RETRY STRATEGY:
     * Attempt < maxRetries → NACK with requeue=false → DLQ mein jaata hai
     * Wait... actually hum manual retry karenge (next Phase mein DLQ consumer).
     * Simple approach: nack(requeue=true) → same queue mein wapas
     * Better approach: re-publish with incremented counter → delay queue
     *
     * Phase 2 mein: Simple nack with requeue
     * Phase 4 mein: Proper exponential backoff retry
     */
    private void handleFailure(TaskMessage taskMessage, Channel channel,
                               long deliveryTag, Exception e, long startTime) {
        long processingTime = System.currentTimeMillis() - startTime;

        log.error("❌ EMAIL task [ID: {}] FAILED: {}", taskMessage.getTaskId(), e.getMessage());

        try {
            int currentAttempt = taskMessage.getCurrentRetryCount() != null
                    ? taskMessage.getCurrentRetryCount() : 0;

            if (taskMessage.isRetryEligible()) {
                // Retry eligible - FAILED mark karo, requeue karo
                taskStatusService.markAsFailed(
                        taskMessage.getTaskId(),
                        currentAttempt + 1,
                        e.getMessage(),
                        processingTime
                );

                // NACK with requeue=true → same queue mein wapas (Phase 4 mein improve karenge)
                channel.basicNack(deliveryTag, false, true);
                log.warn("↩️ Task [ID: {}] requeued for retry (attempt {}/{})",
                        taskMessage.getTaskId(), currentAttempt + 1, taskMessage.getMaxRetries());

            } else {
                // Max retries exhausted - DEAD mark karo
                taskStatusService.markAsDead(taskMessage.getTaskId(), e.getMessage());

                // NACK with requeue=false → DLQ mein jaayega
                channel.basicNack(deliveryTag, false, false);
                log.error("💀 Task [ID: {}] DEAD after {} attempts - sent to DLQ",
                        taskMessage.getTaskId(), currentAttempt);
            }

        } catch (Exception ackException) {
            log.error("CRITICAL: Failed to send ack/nack for task [ID: {}]: {}",
                    taskMessage.getTaskId(), ackException.getMessage());
        }
    }

    private void setupMDC(TaskMessage msg, long deliveryTag) {
        MDC.put("taskId", String.valueOf(msg.getTaskId()));
        MDC.put("correlationId", msg.getCorrelationId());
        MDC.put("deliveryTag", String.valueOf(deliveryTag));
        MDC.put("attempt", String.valueOf(msg.getCurrentRetryCount()));
    }
}