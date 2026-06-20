package com.taskqueue.worker.repository;

import com.taskqueue.worker.entity.Task;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface TaskRepository extends JpaRepository<Task, String> {

    Optional<Task> findByCorrelationId(String correlationId);

    /**
     * Direct SQL update - JPA load-modify-save se zyada efficient
     * Production mein high throughput ke liye yahi use karo
     */
    // ← NAYA: health endpoint ke liye
    long countByStatus(Task.TaskStatus status);
    @Modifying
    @Query("UPDATE Task t SET t.status = :status, t.startedAt = :startedAt, " +
            "t.workerInstanceId = :workerId WHERE t.id = :taskId")
    int markAsProcessing(
            @Param("taskId") String taskId,
            @Param("status") Task.TaskStatus status,
            @Param("startedAt") LocalDateTime startedAt,
            @Param("workerId") String workerId
    );

    @Modifying
    @Query("UPDATE Task t SET t.status = :status, t.completedAt = :completedAt " +
            "WHERE t.id = :taskId")
    int markAsCompleted(
            @Param("taskId") String taskId,
            @Param("status") Task.TaskStatus status,
            @Param("completedAt") LocalDateTime completedAt
    );

    @Modifying
    @Query("UPDATE Task t SET t.status = :status, t.retryCount = :retryCount, " +
            "t.errorMessage = :errorMessage WHERE t.id = :taskId")
    int markAsFailed(
            @Param("taskId") String taskId,
            @Param("status") Task.TaskStatus status,
            @Param("retryCount") Integer retryCount,
            @Param("errorMessage") String errorMessage
    );
}