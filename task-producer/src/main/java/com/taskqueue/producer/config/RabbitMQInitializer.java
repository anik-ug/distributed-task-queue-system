package com.taskqueue.producer.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class RabbitMQInitializer {

    private final RabbitAdmin rabbitAdmin;

    @EventListener(ApplicationReadyEvent.class)
    public void initializeRabbitMQ() {
        log.info("Initializing RabbitMQ infrastructure...");

        rabbitAdmin.initialize();

        log.info("RabbitMQ infrastructure initialized successfully.");
    }
}