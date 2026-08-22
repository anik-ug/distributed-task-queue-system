package com.taskqueue.worker.consumer;

import com.rabbitmq.client.Channel;
import com.taskqueue.worker.config.RabbitMQConfig;
import com.taskqueue.worker.dto.TaskMessage;
import com.taskqueue.worker.processor.NotificationProcessor;
import com.taskqueue.worker.service.TaskStatusService;
import com.taskqueue.worker.service.TaskRetryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class NotificationTaskConsumer {

    private final NotificationProcessor notificationProcessor;
    private final TaskStatusService taskStatusService;
    private final TaskRetryService taskRetryService;
    private final String workerInstanceId;

    @RabbitListener(
            queues = RabbitMQConfig.NOTIFICATION_QUEUE,
            containerFactory = "rabbitListenerContainerFactory"
    )
    public void consumeNotificationTask(
            TaskMessage taskMessage,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) {

        long startTime = System.currentTimeMillis();
        MDC.put("workerId", workerInstanceId);
        MDC.put("taskId", String.valueOf(taskMessage.getTaskId()));

        log.info("═══ Received NOTIFICATION task [ID: {}] ═══", taskMessage.getTaskId());

        try {
            taskStatusService.markAsProcessing(
                    taskMessage.getTaskId(),
                taskMessage.getRetryCount()
            );

            String result = notificationProcessor.process(taskMessage);

            long processingTime = System.currentTimeMillis() - startTime;
            taskStatusService.markAsCompleted(taskMessage.getTaskId(), processingTime);
            channel.basicAck(deliveryTag, false);

                log.info("✅ NOTIFICATION task [ID: {}] completed in {}ms | Result: {}",
                    taskMessage.getTaskId(), processingTime, result);

        } catch (Exception e) {
            long processingTime = System.currentTimeMillis() - startTime;
            try {
                if (taskMessage.isRetryEligible() && taskRetryService.shouldRetry(e)) {
                    boolean scheduled = taskRetryService.scheduleRetry(taskMessage, e, processingTime);
                    if (scheduled) {
                        channel.basicAck(deliveryTag, false);
                        return;
                    }

                    channel.basicNack(deliveryTag, false, true);
                } else {
                    taskStatusService.markAsDead(taskMessage.getTaskId(), e.getMessage());
                    channel.basicNack(deliveryTag, false, false);
                }
            } catch (Exception nackEx) {
                log.error("Ack failed: {}", nackEx.getMessage());
            }
        } finally {
            MDC.clear();
        }
    }
}