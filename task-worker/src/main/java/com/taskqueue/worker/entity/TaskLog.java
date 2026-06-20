package com.taskqueue.worker.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * TaskLog Entity - Complete Audit Trail
 *
 * 💡 WHY AUDIT TRAIL?
 * Real companies mein EVERY state change log hoti hai.
 * Debugging ke liye: "Exactly kya hua aur kab hua?"
 * Compliance ke liye: Financial/Healthcare systems mein mandatory
 * Monitoring ke liye: Slow tasks identify karna
 */
@Entity
@Table(name = "task_logs", indexes = {
        @Index(name = "idx_task_log_task_id", columnList = "taskId"),
        @Index(name = "idx_task_log_created_at", columnList = "createdAt")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String taskId;

    @Column(nullable = false)
    private String action;             // RECEIVED, PROCESSING_STARTED, COMPLETED, FAILED, RETRY_SCHEDULED

    @Column(columnDefinition = "TEXT")
    private String message;            // Human readable message

    private String workerInstanceId;   // Kaunsa worker
    private Integer retryAttempt;      // Kaunsa attempt number

    @Column(columnDefinition = "TEXT")
    private String errorDetails;       // Stack trace (production mein careful)

    private Long processingTimeMs;     // Performance tracking

    @CreationTimestamp
    private LocalDateTime createdAt;
}