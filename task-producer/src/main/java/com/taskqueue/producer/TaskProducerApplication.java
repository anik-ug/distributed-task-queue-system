
package com.taskqueue.producer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * TaskProducerApplication — entry point for the producer microservice.
 *
 * @SpringBootApplication is a composed annotation that enables:
 *   • @Configuration     → this class can declare @Bean methods
 *   • @EnableAutoConfiguration → Spring Boot magic: reads classpath
 *     and auto-configures DataSource, RabbitMQ, Tomcat, Jackson, etc.
 *   • @ComponentScan     → scans all sub-packages for @Component,
 *     @Service, @Repository, @Controller, @RestController, etc.
 *
 * Interview tip: if asked "how does Spring Boot auto-configure itself",
 * the answer is META-INF/spring/org.springframework.boot.autoconfigure
 * .AutoConfiguration.imports — a file listing all auto-config classes.
 * Each one has @ConditionalOnClass/@ConditionalOnProperty guards so
 * only relevant ones activate.
 */
@SpringBootApplication
public class TaskProducerApplication {

    public static void main(String[] args) {
        SpringApplication.run(TaskProducerApplication.class, args);
    }
}