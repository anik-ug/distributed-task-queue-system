package com.taskqueue.producer.service;

import com.taskqueue.producer.dto.TaskRequest;
import com.taskqueue.producer.dto.TaskSubmissionResult;
import com.taskqueue.producer.dto.TaskResponse;
import com.taskqueue.producer.entity.Task;
import com.taskqueue.producer.enums.TaskStatus;
import com.taskqueue.producer.exception.TaskNotFoundException;
import com.taskqueue.producer.messaging.TaskPublisher;
import com.taskqueue.producer.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * TaskService — the business logic layer for task management.
 *
 * RESPONSIBILITIES:
 *   1. Generate task ID (UUID)
 *   2. Map TaskRequest DTO → Task entity
 *   3. Persist task to MySQL (status=QUEUED)
 *   4. Publish task to RabbitMQ via TaskPublisher
 *   5. Map Task entity → TaskResponse DTO
 *   6. Query tasks by ID or status
 *
 * WHAT THIS CLASS DOES NOT DO:
 *   • Knows nothing about HTTP (no @RequestBody, no HttpServletRequest)
 *   • Knows nothing about RabbitMQ internals (delegates to TaskPublisher)
 *   • Knows nothing about SQL (delegates to TaskRepository)
 *
 * This separation (Service is for orchestration only) keeps the class
 * unit-testable: mock the repository + publisher, test the business logic.
 *
 * @Transactional on createTask:
 * The save() and publish() SHOULD be atomic — if publish fails, we'd want
 * to rollback the DB save. However, RabbitMQ publish is not part of the
 * DB transaction (AMQP and JDBC are different resources).
 *
 * For now: if publish fails after save, the task stays in DB with QUEUED
 * status but never gets processed. Phase 4 fixes this with the Outbox Pattern
 * (Transactional Outbox). For Phase 1, this edge case is acceptable.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TaskService {

    private final TaskRepository taskRepository;
    private final TaskPublisher taskPublisher;
    private final ProducerRateLimitService producerRateLimitService;

    /**
     * Creates a new task: validates → persists → publishes → returns response.
     *
     * @Transactional ensures the DB operations are in one transaction.
     * If taskRepository.save() succeeds but taskPublisher.publish() throws,
     * the transaction is NOT rolled back (AMQP is outside JDBC transaction scope).
     * See Phase 4 for the Outbox Pattern solution.
     *
     * @param request validated TaskRequest DTO from controller
     * @return TaskResponse with task ID and status
     */
    @Transactional
    public TaskSubmissionResult createTask(TaskRequest request, String clientKey) {
        producerRateLimitService.assertAllowed(clientKey);

        log.info("Creating task of type [{}] with priority [{}]",
                request.getType(), request.getPriority());

        Task existingTask = taskRepository.findFirstByIdempotencyKey(request.getIdempotencyKey());
        if (existingTask != null) {
            log.info("Duplicate task request detected for idempotencyKey=[{}], returning existing task [id={}]",
                    request.getIdempotencyKey(), existingTask.getId());
            return TaskSubmissionResult.builder()
                    .response(toResponse(existingTask, "Duplicate request detected. Returning existing task."))
                    .created(false)
                    .build();
        }

        // Step 1: Generate a UUID — this is the task's permanent identity
        // UUID.randomUUID() is v4 (random). Statistically, collision probability
        // is negligible for any realistic workload.
        String taskId = UUID.randomUUID().toString();

        // Step 2: Build entity using Lombok's @Builder
        // @Builder.Default fields (retryCount=0, priority=0) are only applied
        // when using the builder — they're overridden by our explicit .priority() call
        Task task = Task.builder()
                .id(taskId)
                .type(request.getType())
                .status(TaskStatus.QUEUED)   // Always start as QUEUED
                .payload(request.getPayload())
            .idempotencyKey(request.getIdempotencyKey())
                .priority(request.getPriority())
                .maxRetries(request.getMaxRetries())
                .retryCount(0)               // Always 0 on creation
                .build();

        // Step 3: Persist to MySQL BEFORE publishing to RabbitMQ.
        // Why this order? The worker will look up the task in MySQL when it processes it.
        // If we published first and the DB save failed, the worker would try to find
        // a task that doesn't exist → NullPointerException in worker.
        Task savedTask = taskRepository.save(task);
        log.info("Task [id={}] persisted to database with status QUEUED", savedTask.getId());

        // Step 4: Publish to RabbitMQ.
        // This is fire-and-forget from the producer's perspective.
        // The message lands in the queue; a worker will pick it up asynchronously.
        taskPublisher.publish(savedTask);

        // Step 5: Map entity → response DTO and return to controller
        // The controller will return this as HTTP 202 Accepted
        return TaskSubmissionResult.builder()
            .response(toResponse(savedTask, "Task queued successfully. Use the task ID to check status."))
            .created(true)
            .build();
    }

    /**
     * Retrieves a task by ID.
     *
     * @param taskId the UUID string
     * @return TaskResponse with current status
     * @throws TaskNotFoundException if no task with this ID exists
     */
    @Transactional(readOnly = true) // readOnly hint optimizes DB reads — no dirty checking
    public TaskResponse getTask(String taskId) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new TaskNotFoundException(taskId));

        String message = buildStatusMessage(task);
        return toResponse(task, message);
    }

    /**
     * Retrieves all tasks (for admin/monitoring purposes).
     * In production, this would be paginated — returning all tasks without
     * pagination on a large dataset causes out-of-memory errors.
     */
    @Transactional(readOnly = true)
    public List<TaskResponse> getAllTasks() {
        return taskRepository.findAll()
                .stream()
                .map(task -> toResponse(task, buildStatusMessage(task)))
                .collect(Collectors.toList());
    }

    /**
     * Maps a Task entity to a TaskResponse DTO.
     *
     * WHY NOT USE A LIBRARY LIKE MAPSTRUCT?
     * MapStruct is a compile-time annotation processor that generates mapping code.
     * For this project, manual mapping is clearer and more educational.
     * In a real project with 20+ entities, MapStruct saves significant time.
     *
     * Private method — mapping is an implementation detail of this service.
     */
    private TaskResponse toResponse(Task task, String message) {
        return TaskResponse.builder()
                .id(task.getId())
                .type(task.getType())
                .status(task.getStatus())
                .priority(task.getPriority())
                .retryCount(task.getRetryCount())
                .createdAt(task.getCreatedAt())
                .updatedAt(task.getUpdatedAt())
                .completedAt(task.getCompletedAt())
                .message(message)
                .build();
    }

    /**
     * Generates a human-readable status message for the API response.
     * Clients can display this directly in their UI.
     */
    private String buildStatusMessage(Task task) {
        return switch (task.getStatus()) {
            case QUEUED      -> "Task is queued and waiting for a worker.";
            case PROCESSING  -> "Task is currently being processed.";
            case COMPLETED   -> "Task completed successfully.";
            case FAILED      -> String.format(
                    "Task failed (attempt %d of %d). %s",
                    task.getRetryCount(),
                    task.getMaxRetries(),
                    task.getRetryCount() < task.getMaxRetries()
                            ? "Will be retried automatically."
                            : "No retries remaining."
            );
            case DEAD_LETTER -> "Task permanently failed and moved to dead letter queue.";
        };
    }
}
