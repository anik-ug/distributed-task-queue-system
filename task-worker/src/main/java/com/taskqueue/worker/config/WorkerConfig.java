package com.taskqueue.worker.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.net.InetAddress;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * Worker Configuration
 *
 * 💡 WORKER INSTANCE ID:
 * Jab multiple workers chal rahe hon, hume pata hona chahiye
 * ki kaunse worker ne kaunsa task process kiya.
 * UUID + hostname se unique ID banate hain.
 * Database mein store hota hai - debugging ke liye invaluable.
 */
@Configuration
public class WorkerConfig {

    /**
     * Unique identifier for this worker instance
     * Har restart pe naya ID - intentional
     * (Rollout tracking ke liye use hota hai)
     */
    @Bean
    public String workerInstanceId() {
        String configuredWorkerId = System.getenv("WORKER_ID");
        if (configuredWorkerId != null && !configuredWorkerId.isBlank()) {
            return configuredWorkerId;
        }

        try {
            String hostname = InetAddress.getLocalHost().getHostName();
            String shortId = UUID.randomUUID().toString().substring(0, 8);
            return hostname + "-" + shortId;
        } catch (Exception e) {
            return "worker-" + UUID.randomUUID().toString().substring(0, 8);
        }
    }

    /**
     * Async Task Executor for processor threads
     *
     * 💡 WHY DEDICATED THREAD POOL?
     * RabbitMQ listener threads ko block nahi karna chahiye.
     * Processor ka actual work alag thread pool mein jaata hai.
     * Yeh thread isolation ka principle hai.
     */
    @Bean(name = "taskProcessorExecutor")
    public Executor taskProcessorExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(5);         // Minimum threads
        executor.setMaxPoolSize(20);         // Maximum threads (load ke time)
        executor.setQueueCapacity(100);      // Task queue before rejection
        executor.setThreadNamePrefix("task-processor-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60); // Graceful shutdown
        executor.initialize();
        return executor;
    }
}