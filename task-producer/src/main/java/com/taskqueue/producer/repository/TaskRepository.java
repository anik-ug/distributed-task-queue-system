package com.taskqueue.producer.repository;

import com.taskqueue.producer.entity.Task;
import com.taskqueue.producer.enums.TaskStatus;
import com.taskqueue.producer.enums.TaskType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * TaskRepository — Spring Data JPA repository for Task entities.
 *
 * By extending JpaRepository<Task, String>, Spring automatically generates:
 *   • save(task)           → INSERT or UPDATE
 *   • findById(id)         → SELECT by PK → returns Optional<Task>
 *   • findAll()            → SELECT all
 *   • deleteById(id)       → DELETE by PK
 *   • count()              → SELECT COUNT(*)
 *   • existsById(id)       → SELECT EXISTS(...)
 *   • ... and many more
 *
 * ZERO SQL written. Zero implementation class needed.
 * This is the power of Spring Data JPA.
 *
 * The String generic parameter is the type of the @Id field (our UUID is a String).
 *
 * INTERVIEW QUESTION: "How does Spring Data JPA generate queries from method names?"
 * ANSWER: Spring parses the method name at startup using a query creation mechanism.
 * findByStatus → WHERE status = ?
 * findByTypeAndStatus → WHERE type = ? AND status = ?
 * findByRetryCountGreaterThan → WHERE retry_count > ?
 * This is called "query derivation" and happens at Spring context startup.
 */
@Repository
public interface TaskRepository extends JpaRepository<Task, String> {

    Task findFirstByIdempotencyKey(String idempotencyKey);

    /**
     * Find all tasks with a given status.
     * SQL generated: SELECT * FROM tasks WHERE status = ?
     *
     * Returns List (not Page) — for production, prefer Page<Task> with Pageable
     * to avoid fetching millions of rows. We'll keep it simple for now.
     */
    List<Task> findByStatus(TaskStatus status);

    /**
     * Find all tasks of a given type.
     * Useful for monitoring: "How many EMAIL tasks are pending?"
     */
    List<Task> findByType(TaskType type);

    /**
     * Find tasks by type and status — for targeted monitoring.
     * SQL: SELECT * FROM tasks WHERE type = ? AND status = ?
     */
    List<Task> findByTypeAndStatus(TaskType type, TaskStatus status);

    /**
     * Custom JPQL query for tasks ready to be retried.
     * JPQL uses entity/field names (Task, retryCount) not table/column names (tasks, retry_count).
     *
     * Why custom query here? Spring Data's query derivation doesn't support
     * "field < other_field" comparisons — it only works with literal values.
     */
    @Query("SELECT t FROM Task t WHERE t.status = 'FAILED' AND t.retryCount < t.maxRetries")
    List<Task> findRetryableTasks();

    /**
     * Count tasks by status — useful for dashboard metrics.
     * SQL: SELECT COUNT(*) FROM tasks WHERE status = ?
     */
    long countByStatus(TaskStatus status);
}