
package com.taskqueue.producer.dto;

import com.taskqueue.producer.enums.TaskType;
import jakarta.validation.constraints.*;
        import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * TaskRequest — the DTO (Data Transfer Object) for incoming task creation requests.
 *
 * WHY A SEPARATE DTO INSTEAD OF USING THE ENTITY DIRECTLY?
 *
 * 1. Security: If you expose your entity directly as @RequestBody, clients can
 *    inject values into fields they shouldn't control (id, status, retryCount).
 *    Imagine a client sending { "status": "COMPLETED" } — your task is marked
 *    complete without ever being processed. DTOs are your firewall.
 *
 * 2. Versioning: Your API contract (DTO) can evolve independently of your
 *    database schema (entity). Renaming a DB column doesn't break your API.
 *
 * 3. Validation placement: Validation annotations (@NotNull, @NotBlank)
 *    belong on DTOs — on the boundary where untrusted input enters.
 *    Never put validation on entities — they're internal, trusted objects.
 *
 * WHAT IS @Valid AND HOW DOES IT WORK?
 * When you annotate a @RequestBody parameter with @Valid in the controller,
 * Spring calls the Bean Validation framework (Hibernate Validator) to check
 * every constraint annotation on this class. If any fail, a
 * MethodArgumentNotValidException is thrown, which our GlobalExceptionHandler catches.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskRequest {

    /**
     * Task type — determines which RabbitMQ queue it goes into.
     * @NotNull catches null values.
     * The enum type itself catches invalid string values (Spring throws a 400 automatically).
     */
    @NotNull(message = "Task type is required (EMAIL, REPORT, or NOTIFICATION)")
    private TaskType type;

    /**
     * The actual task data as a JSON string.
     * Example for EMAIL: {"recipient": "user@example.com", "subject": "Your invoice"}
     * Example for REPORT: {"reportType": "MONTHLY_SALES", "month": "2024-01"}
     *
     * @NotBlank checks: not null AND not empty AND not whitespace-only
     * @Size limits the payload to 10KB to prevent abuse
     */
    @NotBlank(message = "Payload is required — include task-specific data as JSON")
    @Size(max = 10000, message = "Payload must be under 10,000 characters")
    private String payload;

    /**
     * Optional priority. Defaults to 0 in the service layer.
     * Phase 6 will use this to implement priority queues.
     *
     * @Min and @Max prevent abuse (someone sending priority=999999).
     */
    @Builder.Default
    @Min(value = 0, message = "Priority cannot be negative")
    @Max(value = 10, message = "Priority cannot exceed 10")
    private int priority = 0;

    /**
     * Optional max retries override. If not provided, the service defaults to 3.
     * Useful for critical tasks (maxRetries=5) or fire-and-forget tasks (maxRetries=0).
     */
    @Builder.Default
    @Min(value = 0, message = "Max retries cannot be negative")
    @Max(value = 10, message = "Max retries cannot exceed 10")
    private int maxRetries = 3;

    /**
     * Idempotency key supplied by the client.
     * Reusing the same key returns the existing task instead of creating a duplicate.
     */
    @NotBlank(message = "Idempotency key is required")
    @Size(max = 100, message = "Idempotency key must be under 100 characters")
    private String idempotencyKey;
}
