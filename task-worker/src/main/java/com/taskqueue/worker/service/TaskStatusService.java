package com.taskqueue.worker.service;

import com.taskqueue.worker.entity.Task;
import com.taskqueue.worker.entity.TaskLog;
import com.taskqueue.worker.repository.TaskLogRepository;
import com.taskqueue.worker.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * TaskStatusService - Centralized Status Management
 *
 * 💡 WHY CENTRALIZED?
 * Teen alag consumers hain (Email, Report, Notification).
 * Agar har consumer apna status update logic likhta,
 * toh code duplication hoti aur inconsistency aa sakti thi.
 * Single Responsibility: Yeh class sirf status updates handle karti hai.
 *
 * 💡 @Transactional:
 * Task status update aur TaskLog insert - dono ek transaction mein.
 * Ek fail ho toh dono rollback ho - data consistency guaranteed.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TaskStatusService {

    private final TaskRepository taskRepository;
    private final TaskLogRepository taskLogRepository;
    private final String workerInstanceId;

    // ── Mark Task as PROCESSING ──────────────────────────
    @Transactional
    public void markAsProcessing(String taskId, Integer retryAttempt) {
        log.debug("Marking task {} as PROCESSING (attempt: {})", taskId, retryAttempt);

        int updated = taskRepository.markAsProcessing(
                taskId,
                Task.TaskStatus.PROCESSING,
                LocalDateTime.now(),
                workerInstanceId
        );

        if (updated == 0) {
            log.warn("Task {} not found or already in terminal state", taskId);
        }

        saveLog(TaskLog.builder()
                .taskId(taskId)
                .action("PROCESSING_STARTED")
                .message(String.format("Task picked up by worker: %s", workerInstanceId))
                .workerInstanceId(workerInstanceId)
                .retryAttempt(retryAttempt)
                .build());
    }

    // ── Mark Task as COMPLETED ───────────────────────────
    @Transactional
    public void markAsCompleted(String taskId, long processingTimeMs) {
        log.debug("Marking task {} as COMPLETED in {}ms", taskId, processingTimeMs);

        taskRepository.markAsCompleted(
                taskId,
                Task.TaskStatus.COMPLETED,
                LocalDateTime.now()
        );

        saveLog(TaskLog.builder()
                .taskId(taskId)
                .action("COMPLETED")
                .message("Task processed successfully")
                .workerInstanceId(workerInstanceId)
                .processingTimeMs(processingTimeMs)
                .build());
    }

    // ── Mark Task as FAILED (retry eligible) ────────────
    @Transactional
    public void markAsFailed(String taskId, Integer retryCount,
                             String errorMessage, long processingTimeMs) {
        log.warn("Marking task {} as FAILED (attempt: {}) - {}", taskId, retryCount, errorMessage);

        taskRepository.markAsFailed(
                taskId,
                Task.TaskStatus.FAILED,
                retryCount,
                truncate(errorMessage, 500)  // DB column size limit
        );

        saveLog(TaskLog.builder()
                .taskId(taskId)
                .action("FAILED")
                .message(String.format("Task failed on attempt %d: %s", retryCount, errorMessage))
                .workerInstanceId(workerInstanceId)
                .retryAttempt(retryCount)
                .errorDetails(errorMessage)
                .processingTimeMs(processingTimeMs)
                .build());
    }

    // ── Mark Task as DEAD (max retries exhausted) ────────
    @Transactional
    public void markAsDead(String taskId, String errorMessage) {
        log.error("Task {} marked as DEAD - moving to DLQ", taskId);

        taskRepository.markAsFailed(
                taskId,
            Task.TaskStatus.DEAD_LETTER,
                null,
                "MAX_RETRIES_EXHAUSTED: " + truncate(errorMessage, 400)
        );

        saveLog(TaskLog.builder()
                .taskId(taskId)
                .action("DEAD_LETTERED")
                .message("Max retries exhausted - task moved to Dead Letter Queue")
                .workerInstanceId(workerInstanceId)
                .errorDetails(errorMessage)
                .build());
    }

    // ── Log a Retry Attempt ──────────────────────────────
    @Transactional
    public void logRetryScheduled(String taskId, int retryAttempt, long delayMs) {
        saveLog(TaskLog.builder()
                .taskId(taskId)
                .action("RETRY_SCHEDULED")
                .message(String.format("Retry attempt %d scheduled after %dms delay",
                        retryAttempt, delayMs))
                .workerInstanceId(workerInstanceId)
                .retryAttempt(retryAttempt)
                .build());
    }

    // ── Private Helper ───────────────────────────────────
    private void saveLog(TaskLog taskLog) {
        try {
            taskLogRepository.save(taskLog);
        } catch (Exception e) {
            // Log save fail hone se main flow block nahi hona chahiye
            log.error("Failed to save task log: {}", e.getMessage());
        }
    }

    private String truncate(String text, int maxLength) {
        if (text == null) return null;
        return text.length() <= maxLength ? text : text.substring(0, maxLength) + "...";
    }
}