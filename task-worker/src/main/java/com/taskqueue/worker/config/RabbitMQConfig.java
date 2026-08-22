package com.taskqueue.worker.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ Configuration - Worker Side
 *
 * 💡 WHY DUPLICATE CONFIG?
 * Worker aur Producer alag services hain - unke alag Spring contexts hain.
 * Dono ko RabbitMQ se connect karna hai, isliye dono mein config chahiye.
 * In production, yeh shared library mein ja sakta hai (common-lib module).
 *
 * 💡 IDEMPOTENT DECLARATIONS:
 * RabbitMQ mein queue/exchange already exist karte hain (Producer ne banaye),
 * toh duplicate declaration silently ignore hoti hai - koi error nahi.
 */
@Configuration
public class RabbitMQConfig {

    // ── Queue Names ─────────────────────────────────────
    public static final String EMAIL_QUEUE        = "email.queue";
    public static final String REPORT_QUEUE       = "report.queue";
    public static final String NOTIFICATION_QUEUE = "notification.queue";
    public static final String DEAD_LETTER_QUEUE  = "dead.letter.queue";
    public static final String EMAIL_RETRY_QUEUE   = "email.retry.queue";
    public static final String REPORT_RETRY_QUEUE  = "report.retry.queue";
    public static final String NOTIFICATION_RETRY_QUEUE = "notification.retry.queue";

    // ── Exchange Names ──────────────────────────────────
    public static final String TASK_EXCHANGE      = "task.exchange";
    public static final String RETRY_EXCHANGE     = "task.retry.exchange";
    public static final String DLX_EXCHANGE       = "task.dlx.exchange";

    // ── Routing Keys ────────────────────────────────────
    public static final String EMAIL_ROUTING_KEY        = "task.email";
    public static final String REPORT_ROUTING_KEY       = "task.report";
    public static final String NOTIFICATION_ROUTING_KEY = "task.notification";

    // ── Retry settings ──────────────────────────────────
    public static final long MAX_DELAY_MS = 60_000L;

    // ── Message Converter ───────────────────────────────
    /**
     * Jackson converter: JSON bytes → Java Object
     * Producer ne Jackson se serialize kiya tha,
     * Worker Jackson se deserialize karega.
     */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * RabbitTemplate configure karna -
     * Worker bhi retry mein messages re-publish karega
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter());
        template.setMandatory(true);
        return template;
    }

    @Bean
    public DirectExchange retryExchange() {
        return new DirectExchange(RETRY_EXCHANGE, true, false);
    }

    /**
     * Listener Container Factory
     *
     * 💡 WHY CUSTOM FACTORY?
     * Default factory mein JSON converter nahi hota.
     * Hum apna Jackson converter inject kar rahe hain.
     * Prefetch aur acknowledge mode bhi yahan set ho sakta hai
     * (ya application.yml mein - dono work karte hain).
     */
    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(jsonMessageConverter());
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setPrefetchCount(1);    // Fair dispatch - ek time mein 1 message
        return factory;
    }

    @Bean
    public Queue emailRetryQueue() {
        return QueueBuilder.durable(EMAIL_RETRY_QUEUE)
                .withArgument("x-dead-letter-exchange", TASK_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", EMAIL_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue reportRetryQueue() {
        return QueueBuilder.durable(REPORT_RETRY_QUEUE)
                .withArgument("x-dead-letter-exchange", TASK_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", REPORT_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue notificationRetryQueue() {
        return QueueBuilder.durable(NOTIFICATION_RETRY_QUEUE)
                .withArgument("x-dead-letter-exchange", TASK_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", NOTIFICATION_ROUTING_KEY)
                .build();
    }

    @Bean
    public Binding emailRetryBinding(Queue emailRetryQueue, DirectExchange retryExchange) {
        return BindingBuilder.bind(emailRetryQueue).to(retryExchange).with(EMAIL_ROUTING_KEY);
    }

    @Bean
    public Binding reportRetryBinding(Queue reportRetryQueue, DirectExchange retryExchange) {
        return BindingBuilder.bind(reportRetryQueue).to(retryExchange).with(REPORT_ROUTING_KEY);
    }

    @Bean
    public Binding notificationRetryBinding(Queue notificationRetryQueue, DirectExchange retryExchange) {
        return BindingBuilder.bind(notificationRetryQueue).to(retryExchange).with(NOTIFICATION_ROUTING_KEY);
    }

    public static String resolveRoutingKey(String taskType) {
        return switch (taskType) {
            case "EMAIL" -> EMAIL_ROUTING_KEY;
            case "REPORT" -> REPORT_ROUTING_KEY;
            case "NOTIFICATION" -> NOTIFICATION_ROUTING_KEY;
            default -> throw new IllegalArgumentException("Unsupported task type: " + taskType);
        };
    }
}