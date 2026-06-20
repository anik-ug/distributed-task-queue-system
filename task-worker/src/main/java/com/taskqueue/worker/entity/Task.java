package com.taskqueue.worker.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Task Entity - Producer ne banaya tha, Worker status update karega
 *
 * 💡 WHY SHARED DB?
 * Producer aur Worker same MySQL DB use kar rahe hain.
 * Yeh "Shared Database" pattern hai jo microservices mein use hota hai
 * jab services closely related hoon.
 * Real companies mein separate DBs hoti hain — Phase 6 mein discuss karenge.
 */
@Entity
@Table(name = "tasks")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private String id;

    @Column(nullable = false)
    private String taskType;

    @Column(columnDefinition = "TEXT")
    private String payload;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private TaskStatus status;

    @Column(nullable = false)
    private Integer priority;

    private Integer maxRetries;
    private Integer retryCount;
    private String correlationId;
    private String errorMessage;       // Failure reason store karta hai
    private String workerInstanceId;   // Kaunse worker ne process kiya

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    private LocalDateTime startedAt;   // Processing shuru
    private LocalDateTime completedAt; // Processing khatam

    // ── Status Enum ──────────────────────────────────────
    public enum TaskStatus {
        PENDING,       // Queue mein wait kar raha hai
        PROCESSING,    // Worker ne utha liya
        COMPLETED,     // Successfully done
        FAILED,        // Failed - retry eligible
        DEAD           // Max retries exhaust - DLQ mein gaya
    }
}