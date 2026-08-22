
package com.taskqueue.producer.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;

/**
 * RabbitMQConfig — declares all RabbitMQ infrastructure as Spring beans.
 *
 * WHY DECLARE QUEUES AND EXCHANGES AS BEANS?
 *
 * When Spring starts, it detects all Queue, Exchange, and Binding beans and
 * automatically declares them in RabbitMQ if they don't exist yet.
 * This is called "auto-declaration" and it means:
 *   1. You never need to manually create queues in the RabbitMQ Management UI
 *   2. If RabbitMQ restarts and loses config, Spring recreates everything on next start
 *   3. Your infrastructure is version-controlled alongside your code
 *
 * WHAT IS A DEAD LETTER EXCHANGE (DLX)?
 *
 * A DLX is a safety net. When a message is:
 *   • Rejected (basic.reject / basic.nack) by a consumer
 *   • Expired due to message TTL
 *   • Queue is full (x-max-length exceeded)
 * ...the message is "dead lettered" — routed to the DLX instead of being lost.
 *
 * The DLX then routes the message to the Dead Letter Queue (DLQ) where you can:
 *   • Inspect failed messages
 *   • Replay them after fixing the bug
 *   • Alert on-call engineers
 *
 * Without a DLQ, failed messages vanish into the void. In production, this is
 * unacceptable — every message represents real user data or business work.
 */
@Configuration
public class RabbitMQConfig {

    // ──────────────────────────────────────────────────────────────────
    // Inject config values from application.yml
    // ──────────────────────────────────────────────────────────────────
    @Value("${taskqueue.rabbitmq.exchange.name}")
    private String exchangeName;

    @Value("${taskqueue.rabbitmq.queues.email}")
    private String emailQueue;

    @Value("${taskqueue.rabbitmq.queues.report}")
    private String reportQueue;

    @Value("${taskqueue.rabbitmq.queues.notification}")
    private String notificationQueue;

    @Value("${taskqueue.rabbitmq.queues.dead-letter}")
    private String deadLetterQueue;

    @Value("${taskqueue.rabbitmq.routing-keys.email}")
    private String emailRoutingKey;

    @Value("${taskqueue.rabbitmq.routing-keys.report}")
    private String reportRoutingKey;

    @Value("${taskqueue.rabbitmq.routing-keys.notification}")
    private String notificationRoutingKey;

    @Value("${taskqueue.rabbitmq.dlx.name}")
    private String dlxExchangeName;

    @Bean
    public RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        RabbitAdmin rabbitAdmin = new RabbitAdmin(connectionFactory);
        rabbitAdmin.setAutoStartup(true);
        return rabbitAdmin;
    }
    // ══════════════════════════════════════════════════════════════════
    // EXCHANGES
    // ══════════════════════════════════════════════════════════════════

    /**
     * Main exchange — Direct Exchange.
     *
     * DirectExchange routes messages by exact routingKey match.
     * Publisher sends routingKey="email" → only email.queue receives it.
     *
     * Parameters:
     *   name: identifier used by publishers when sending messages
     *   durable: true → survives RabbitMQ restart (ALWAYS true in production)
     *   autoDelete: false → don't delete when last binding is removed
     */
    @Bean
    public DirectExchange taskExchange() {
        return new DirectExchange(exchangeName, true, false);
    }

    /**
     * Dead Letter Exchange — also a DirectExchange.
     *
     * When a message is dead-lettered from any queue, RabbitMQ routes it here.
     * We then bind this exchange to our DLQ.
     *
     * The DLX is configured on each queue via x-dead-letter-exchange argument.
     * See the queue declarations below.
     */
    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(dlxExchangeName, true, false);
    }


    // ══════════════════════════════════════════════════════════════════
    // QUEUES — Three task queues + one dead letter queue
    // ══════════════════════════════════════════════════════════════════

    /**
     * Email queue with Dead Letter Exchange configured.
     *
     * QueueBuilder.durable() → queue survives RabbitMQ restart (critical!)
     * .withArgument("x-dead-letter-exchange", dlxExchangeName)
     *   → When a message dies in this queue, route it to dlxExchangeName
     * .withArgument("x-dead-letter-routing-key", "dead.letter")
     *   → Use this routing key when dead-lettering (DLQ is bound to this key)
     *
     * WITHOUT durable=true: RabbitMQ restart = ALL queued messages lost.
     * Never use non-durable queues in production.
     */
    @Bean
    public Queue emailTaskQueue() {
        return QueueBuilder
                .durable(emailQueue)
                .withArgument("x-max-priority", 10)
                .withArgument("x-dead-letter-exchange", dlxExchangeName)
                .withArgument("x-dead-letter-routing-key", "dead.letter")
                .build();
    }

    @Bean
    public Queue reportTaskQueue() {
        return QueueBuilder
                .durable(reportQueue)
                .withArgument("x-max-priority", 10)
                .withArgument("x-dead-letter-exchange", dlxExchangeName)
                .withArgument("x-dead-letter-routing-key", "dead.letter")
                .build();
    }

    @Bean
    public Queue notificationTaskQueue() {
        return QueueBuilder
                .durable(notificationQueue)
                .withArgument("x-max-priority", 10)
                .withArgument("x-dead-letter-exchange", dlxExchangeName)
                .withArgument("x-dead-letter-routing-key", "dead.letter")
                .build();
    }

    /**
     * Dead Letter Queue — where failed messages end up.
     *
     * This queue does NOT have its own DLX — messages that die here are gone.
     * (We don't want infinite dead-lettering loops.)
     *
     * Operations team tasks for DLQ:
     *   1. Monitor the DLQ depth (alert if > 0)
     *   2. Inspect messages to find the bug
     *   3. Fix the bug
     *   4. Replay messages from DLQ back to the original queue
     */
    @Bean
    public Queue deadLetterTaskQueue() {
        return QueueBuilder
                .durable(deadLetterQueue)
                .build();  // No DLX on the DLQ itself
    }


    // ══════════════════════════════════════════════════════════════════
    // BINDINGS — Wire exchanges to queues
    // ══════════════════════════════════════════════════════════════════

    /**
     * Binding: task.exchange --[email]--> email.queue
     *
     * When a message arrives at taskExchange() with routingKey="email",
     * RabbitMQ delivers it to emailTaskQueue().
     *
     * The BindingBuilder fluent API reads like plain English:
     * "Bind emailTaskQueue TO taskExchange WITH routingKey emailRoutingKey"
     */
    @Bean
    public Binding emailBinding(Queue emailTaskQueue, DirectExchange taskExchange) {
        return BindingBuilder
                .bind(emailTaskQueue)
                .to(taskExchange)
                .with(emailRoutingKey);
    }

    @Bean
    public Binding reportBinding(Queue reportTaskQueue, DirectExchange taskExchange) {
        return BindingBuilder
                .bind(reportTaskQueue)
                .to(taskExchange)
                .with(reportRoutingKey);
    }

    @Bean
    public Binding notificationBinding(Queue notificationTaskQueue, DirectExchange taskExchange) {
        return BindingBuilder
                .bind(notificationTaskQueue)
                .to(taskExchange)
                .with(notificationRoutingKey);
    }

    /**
     * DLQ Binding: dlx.exchange --[dead.letter]--> dead.letter.queue
     *
     * When a message is dead-lettered from email/report/notification queues,
     * it arrives at deadLetterExchange() with routingKey "dead.letter".
     * This binding routes it to the deadLetterTaskQueue().
     */
    @Bean
    public Binding deadLetterBinding(Queue deadLetterTaskQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder
                .bind(deadLetterTaskQueue)
                .to(deadLetterExchange)
                .with("dead.letter");
    }


    // ══════════════════════════════════════════════════════════════════
    // MESSAGE CONVERTER — JSON serialization
    // ══════════════════════════════════════════════════════════════════

    /**
     * Jackson2JsonMessageConverter — converts Java objects to/from JSON messages.
     *
     * WITHOUT this bean: Spring AMQP uses Java serialization (binary format).
     * Java serialization is:
     *   • Not human-readable (can't inspect in RabbitMQ Management UI)
     *   • Not cross-language compatible
     *   • A security risk (deserialization attacks)
     *
     * WITH this bean: messages are stored as JSON strings in RabbitMQ.
     * You can open the RabbitMQ UI and read the message body directly.
     *
     * This converter is automatically used by RabbitTemplate and @RabbitListener
     * when registered as a Spring bean.
     */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * RabbitTemplate — the Spring abstraction for publishing messages.
     *
     * We override the default RabbitTemplate here to:
     *   1. Use our JSON message converter (not Java serialization)
     *   2. Enable mandatory publishing (get callback if message is unroutable)
     *
     * This bean is injected into TaskPublisher and used to send messages.
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter());

        // mandatory = true means if the exchange can't route the message
        // (no matching binding), we get a ReturnCallback instead of silent loss.
        // This catches routing key typos in development.
        template.setMandatory(true);

        return template;
    }
}