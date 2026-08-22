package com.taskqueue.producer.entity;

import com.taskqueue.producer.enums.TaskStatus;
import com.taskqueue.producer.enums.TaskType;
import jakarta.persistence.*;
        import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Task — the JPA entity that maps directly to the `tasks` MySQL table.
 *
 * DESIGN DECISIONS:
 *
 * 1. @Data from Lombok generates: getters, setters, equals(), hashCode(), toString()
 *    CAUTION: @Data on JPA entities can cause issues with Hibernate's lazy loading
 *    and proxy objects. The safer approach is to override equals/hashCode manually
 *    using only the ID. For this project, @Data is fine as all relationships are EAGER.
 *
 * 2. @Builder gives us a fluent API: Task.builder().type(EMAIL).status(QUEUED).build()
 *    Much cleaner than a constructor with 10 parameters.
 *
 * 3. @NoArgsConstructor is REQUIRED by JPA/Hibernate — it creates entity instances
 *    via reflection and needs a no-args constructor. Without it, you get an error.
 *
 * 4. @AllArgsConstructor is required by @Builder when @NoArgsConstructor is present.
 */
@Entity
@Table(
        name = "tasks",
        indexes = {
                // Declare indexes here so Hibernate's schema validation passes.
                // The actual indexes are created by init.sql.
                @Index(name = "idx_status", columnList = "status"),
                @Index(name = "idx_type",   columnList = "type"),
                @Index(name = "idx_idempotency_key", columnList = "idempotency_key"),
                @Index(name = "idx_created", columnList = "created_at")
        }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Task {

    /**
     * UUID primary key — generated BEFORE insert, not by the database.
     *
     * UUID.randomUUID() in Java gives us a v4 UUID.
     * This means we know the ID before the DB row exists — important for
     * returning the ID to the client immediately via the API response,
     * even if the DB write is slightly delayed.
     *
     * Alternative: ULID (Universally Unique Lexicographically Sortable Identifier)
     * — ULIDs are sortable by time, which UUIDs are not. Worth knowing for interviews.
     */
    @Id
    @Column(length = 36, nullable = false)
    private String id;

    /**
     * Task type stored as a String in the DB column.
     * EnumType.STRING is always preferred over EnumType.ORDINAL.
     * With ORDINAL, adding a new enum value changes all the DB ordinals.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 50)
    private TaskType type;

    /**
     * Status follows the state machine defined in TaskStatus enum.
     * ALWAYS set to QUEUED on creation.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private TaskStatus status;

    /**
     * JSON payload stored as text.
     * Could be: {"recipient": "user@example.com", "subject": "Invoice #123"}
     * Using @Lob tells Hibernate this might be large — maps to TEXT in MySQL.
     */
    @Lob
    @Column(name = "payload", nullable = false, columnDefinition = "TEXT")
    private String payload;

        /**
         * Client-supplied idempotency key.
         * Prevents duplicate task creation if the client retries the same request.
         */
        @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
        private String idempotencyKey;

    /**
     * Priority for future use (Phase 6 — priority queues).
     * Default: 0. Higher values = higher priority.
     */
    @Column(name = "priority", nullable = false)
    @Builder.Default
    private int priority = 0;

    /**
     * Retry tracking — incremented by the worker on each failure.
     */
    @Column(name = "retry_count", nullable = false)
    @Builder.Default
    private int retryCount = 0;

    @Column(name = "max_retries", nullable = false)
    @Builder.Default
    private int maxRetries = 3;

    /**
     * Last error message — overwritten on each failure attempt.
     * Check task_logs for the full history.
     */
    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    /**
     * @CreationTimestamp — Hibernate sets this automatically on INSERT.
     * updatable = false means Hibernate won't touch it on UPDATE.
     */
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * @UpdateTimestamp — Hibernate updates this automatically on every UPDATE.
     */
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /**
     * Set when status transitions to COMPLETED or DEAD_LETTER.
     * Null until task reaches a terminal state.
     */
    @Column(name = "completed_at")
    private LocalDateTime completedAt;
}
