package com.taskqueue.worker.exception;

/**
 * TaskProcessingException - Custom Exception for Worker Service
 *
 * 💡 WHY CUSTOM EXCEPTION?
 * Generic RuntimeException se hum distinguish nahi kar sakte ki
 * error task processing se aayi ya kuch aur se.
 *
 * Two types of failures in distributed systems:
 * - RETRYABLE: Network timeout, temporary DB issue → retry karo
 * - NON-RETRYABLE: Invalid payload, business rule violation → DLQ mein bhejo
 *
 * Yeh distinction bahut important hai — wrong data ko retry karna
 * sirf queue clog karta hai, fix nahi hoti.
 */
public class TaskProcessingException extends RuntimeException {

    private final boolean retryable;
    private final String taskId;

    // Retryable failure - network/temporary issues
    public TaskProcessingException(String taskId, String message, boolean retryable) {
        super(message);
        this.taskId = taskId;
        this.retryable = retryable;
    }

    // Retryable failure with cause
    public TaskProcessingException(String taskId, String message, boolean retryable, Throwable cause) {
        super(message, cause);
        this.taskId = taskId;
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public String getTaskId() {
        return taskId;
    }

    // ── Static factory methods - readable code ke liye ──

    /**
     * Use when: network timeout, DB temporarily down, external API unavailable
     */
    public static TaskProcessingException retryable(String taskId, String message) {
        return new TaskProcessingException(taskId, message, true);
    }

    public static TaskProcessingException retryable(String taskId, String message, Throwable cause) {
        return new TaskProcessingException(taskId, message, true, cause);
    }

    /**
     * Use when: malformed payload, invalid data, business rule violated
     * Retrying won't help — send straight to DLQ
     */
    public static TaskProcessingException nonRetryable(String taskId, String message) {
        return new TaskProcessingException(taskId, message, false);
    }

    public static TaskProcessingException nonRetryable(String taskId, String message, Throwable cause) {
        return new TaskProcessingException(taskId, message, false, cause);
    }

    @Override
    public String toString() {
        return String.format("TaskProcessingException{taskId=%s, retryable=%s, message='%s'}",
                taskId, retryable, getMessage());
    }
}