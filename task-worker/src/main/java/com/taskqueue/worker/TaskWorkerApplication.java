package com.taskqueue.worker;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync        // Async processing enable karta hai
@Slf4j
public class TaskWorkerApplication {

    public static void main(String[] args) {
        SpringApplication.run(TaskWorkerApplication.class, args);
        log.info("╔══════════════════════════════════════════╗");
        log.info("║     Task Worker Service Started          ║");
        log.info("║     Listening on RabbitMQ queues...      ║");
        log.info("╚══════════════════════════════════════════╝");
    }
}

