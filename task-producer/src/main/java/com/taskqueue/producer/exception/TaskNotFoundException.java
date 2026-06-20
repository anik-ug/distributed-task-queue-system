
package com.taskqueue.producer.exception;

/**
 * TaskNotFoundException — thrown when a task ID doesn't exist in the database.
 *
 * WHY EXTEND RuntimeException AND NOT Exception?
 *
 * Checked exceptions (extending Exception) force every caller to either catch
 * or declare "throws TaskNotFoundException". This creates noisy method signatures
 * and pushes exception handling into layers that shouldn't know about it.
 *
 * Unchecked exceptions (extending RuntimeException) bubble up naturally to the
 * GlobalExceptionHandler. Spring's @ControllerAdvice catches them centrally.
 * This is the pattern recommended by Spring and used by all major frameworks.
 *
 * The alternative debate (checked vs unchecked) is a classic Java interview topic.
 * The modern Java (Spring/Lombok/JPA) consensus is: use unchecked.
 */
public class TaskNotFoundException extends RuntimeException {

    private final String taskId;

    public TaskNotFoundException(String taskId) {
        // Descriptive message is important — it appears in logs
        super("Task not found with id: " + taskId);
        this.taskId = taskId;
    }

    public String getTaskId() {
        return taskId;
    }
}