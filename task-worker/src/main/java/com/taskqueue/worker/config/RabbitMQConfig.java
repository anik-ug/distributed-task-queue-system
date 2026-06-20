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

    // ── Exchange Names ──────────────────────────────────
    public static final String TASK_EXCHANGE      = "task.exchange";
    public static final String DLX_EXCHANGE       = "dead.letter.exchange";

    // ── Routing Keys ────────────────────────────────────
    public static final String EMAIL_ROUTING_KEY        = "task.email";
    public static final String REPORT_ROUTING_KEY       = "task.report";
    public static final String NOTIFICATION_ROUTING_KEY = "task.notification";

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
        return template;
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
}