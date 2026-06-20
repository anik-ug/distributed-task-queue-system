package com.taskqueue.producer.dto;

import com.taskqueue.producer.enums.TaskStatus;
import com.taskqueue.producer.enums.TaskType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * TaskResponse — what we return to the client after task submission or query.
 *
 * This is the outbound DTO. Notice what it includes vs what it excludes:
 *
 * INCLUDED: id, type, status, priority, retryCount, timestamps
 *   → These are safe for the client to see
 *
 * EXCLUDED: payload (could contain sensitive PII like email addresses),
 *           maxRetries (internal config), errorMessage (internal detail)
 *   → These are implementation details the client doesn't need
 *
 * For a real system, you'd have different response DTOs:
 *   TaskSummaryResponse (list view — minimal fields)
 *   TaskDetailResponse (single view — more fields)
 *   AdminTaskResponse (admin API — all fields including errorMessage)
 *
 * The @Builder.Default pattern with @Builder on a DTO is useful when
 * assembling responses from multiple data sources.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskResponse {

    private String id;
    private TaskType type;
    private TaskStatus status;
    private int priority;
    private int retryCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime completedAt;

    /**
     * A human-readable message for the client.
     * On creation: "Task queued successfully"
     * On status check: "Task is currently being processed"
     * On error: "Task failed after 3 attempts"
     */
    private String message;
}