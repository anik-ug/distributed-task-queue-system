
package com.taskqueue.producer.messaging;

import com.taskqueue.producer.entity.Task;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * TaskPublisher — responsible for publishing task messages to RabbitMQ.
 *
 * This class is the ONLY place in the producer that knows about RabbitMQ.
 * The service layer calls publish(task) — it doesn't know or care about
 * exchanges, routing keys, or AMQP protocol details.
 *
 * This separation means:
 *   • You can swap RabbitMQ for Kafka/SQS by changing only this class
 *   • You can unit-test TaskService by mocking TaskPublisher
 *   • RabbitMQ changes don't ripple through the whole codebase
 *
 * @Component registers this as a Spring bean (singleton by default).
 * @RequiredArgsConstructor generates a constructor for final fields —
 *   Spring uses this for dependency injection (constructor injection > field injection).
 * @Slf4j generates: private static final Logger log = LoggerFactory.getLogger(TaskPublisher.class);
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TaskPublisher {

    /**
     * RabbitTemplate — the main Spring AMQP class for sending messages.
     * Configured in RabbitMQConfig with JSON conversion.
     *
     * Why constructor injection (@RequiredArgsConstructor + final)?
     *   • Guarantees the dependency is set at object creation time
     *   • Makes the class testable without Spring context (just pass a mock)
     *   • Lombok generates the constructor from all final fields
     */
    private final RabbitTemplate rabbitTemplate;

    @Value("${taskqueue.rabbitmq.exchange.name}")
    private String exchangeName;

    @Value("${taskqueue.rabbitmq.routing-keys.email}")
    private String emailRoutingKey;

    @Value("${taskqueue.rabbitmq.routing-keys.report}")
    private String reportRoutingKey;

    @Value("${taskqueue.rabbitmq.routing-keys.notification}")
    private String notificationRoutingKey;

    /**
     * Publish a task to the appropriate RabbitMQ queue based on its type.
     *
     * Message structure (what the worker receives):
     * {
     *   "taskId": "550e8400-e29b-41d4-a716-446655440000",
     *   "type": "EMAIL",
     *   "payload": "{\"recipient\": \"user@example.com\", ...}",
     *   "priority": 0,
     *   "retryCount": 0,
     *   "maxRetries": 3
     * }
     *
     * @param task the persisted Task entity (must have an ID)
     */
    public void publish(Task task) {
        String routingKey = resolveRoutingKey(task);

        // Build the message payload — a simple Map that Jackson will serialize to JSON
        // We don't send the full Task entity — we send only what the worker needs
        Map<String, Object> message = buildMessage(task);

        log.info("Publishing task [id={}, type={}, routingKey={}] to exchange [{}]",
                task.getId(), task.getType(), routingKey, exchangeName);

        /*
         * rabbitTemplate.convertAndSend:
         *   arg 1: exchange name — where the message enters RabbitMQ
         *   arg 2: routing key — how RabbitMQ routes it to a queue
         *   arg 3: message object — converted to JSON by Jackson2JsonMessageConverter
         *
         * The exchange + routing key combination determines WHICH queue gets this message.
         * The binding we declared in RabbitMQConfig wires the routing key to the queue.
         */
        rabbitTemplate.convertAndSend(exchangeName, routingKey, message, rabbitMessage -> {
            rabbitMessage.getMessageProperties().setPriority(task.getPriority());
            rabbitMessage.getMessageProperties().setMessageId(task.getId());
            rabbitMessage.getMessageProperties().setHeader("idempotencyKey", task.getIdempotencyKey());
            return rabbitMessage;
        });

        log.info("Task [id={}] published successfully to [{}]",
                task.getId(), routingKey);
    }

    /**
     * Determines which routing key to use based on task type.
     *
     * This method is the ONLY place that knows the mapping between
     * task type and routing key. Centralizing this prevents inconsistency.
     */
    private String resolveRoutingKey(Task task) {
        return switch (task.getType()) {
            case EMAIL        -> emailRoutingKey;
            case REPORT       -> reportRoutingKey;
            case NOTIFICATION -> notificationRoutingKey;
        };
        // Java switch expressions with enums are exhaustive — if you add a new
        // TaskType without updating this switch, the compiler will catch it.
        // This is why enums + switch expressions are better than String comparisons.
    }

    /**
     * Builds the message map that will be serialized to JSON.
     *
     * WHY A MAP AND NOT THE TASK ENTITY DIRECTLY?
     * 1. The entity has Hibernate proxies/lazy fields that cause serialization issues
     * 2. We control exactly which fields the worker receives — explicit contract
     * 3. If we change the entity, the message contract stays stable
     */
    private Map<String, Object> buildMessage(Task task) {
        Map<String, Object> message = new HashMap<>();
        message.put("taskId",     task.getId());
        message.put("type",       task.getType().name());
        message.put("correlationId", task.getId());
        message.put("payload",    task.getPayload());
        message.put("priority",   task.getPriority());
        message.put("retryCount", task.getRetryCount());
        message.put("maxRetries", task.getMaxRetries());
        return message;
    }
}
