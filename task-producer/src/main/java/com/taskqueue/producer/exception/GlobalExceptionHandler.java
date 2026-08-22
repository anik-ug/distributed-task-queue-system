package com.taskqueue.producer.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.HttpHeaders;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * GlobalExceptionHandler — intercepts ALL exceptions thrown from controllers.
 *
 * @RestControllerAdvice = @ControllerAdvice + @ResponseBody
 * Any @ExceptionHandler method here automatically serializes the return value
 * to JSON. This is how you get clean { "error": "...", "message": "..." }
 * responses instead of Spring Boot's default HTML "Whitelabel Error Page".
 *
 * WHY CENTRALIZED EXCEPTION HANDLING?
 *
 * Without this class, every controller method would need try-catch blocks.
 * You'd repeat the same error formatting code everywhere. Changing the error
 * response shape would require touching every controller.
 *
 * With @RestControllerAdvice: write the handler once, it applies everywhere.
 * Controllers stay clean — they only contain happy-path logic.
 *
 * This is the standard pattern in production Spring Boot services at companies
 * like Netflix, Uber, and Amazon.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    /**
     * Standard error response shape.
     * All errors return this structure — consistent API contract.
     */
    private Map<String, Object> buildErrorResponse(HttpStatus status, String error, Object message) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now().toString());
        body.put("status", status.value());
        body.put("error", error);
        body.put("message", message);
        return body;
    }

    /**
     * Handles @Valid validation failures.
     *
     * Triggered when: @RequestBody fails validation (e.g. @NotNull field is null)
     * HTTP Status: 400 Bad Request
     *
     * Returns field-level errors:
     * {
     *   "status": 400,
     *   "error": "Validation Failed",
     *   "message": {
     *     "type": "Task type is required",
     *     "payload": "Payload is required"
     *   }
     * }
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationErrors(
            MethodArgumentNotValidException ex) {

        // Collect all field errors into a map: { "fieldName": "error message" }
        Map<String, String> fieldErrors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            fieldErrors.put(fieldName, errorMessage);
        });

        log.warn("Validation failed: {}", fieldErrors);
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(buildErrorResponse(HttpStatus.BAD_REQUEST, "Validation Failed", fieldErrors));
    }

    /**
     * Handles task not found errors.
     *
     * Triggered when: GET /api/tasks/{id} with a non-existent ID
     * HTTP Status: 404 Not Found
     */
    @ExceptionHandler(TaskNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleTaskNotFound(
            TaskNotFoundException ex, WebRequest request) {

        log.warn("Task not found: {}", ex.getTaskId());
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(buildErrorResponse(
                        HttpStatus.NOT_FOUND,
                        "Task Not Found",
                        ex.getMessage()
                ));
    }

    /**
     * Handles RabbitMQ publish failures.
     *
     * If RabbitMQ is down when a task is submitted, we want a clean error,
     * not a 500 with a stack trace exposed to the client.
     *
     * NOTE: In Phase 4 we'll add an outbox pattern so tasks queued during
     * RabbitMQ outages are retried automatically. For now, we return an error.
     */
    @ExceptionHandler(org.springframework.amqp.AmqpException.class)
    public ResponseEntity<Map<String, Object>> handleAmqpException(
            org.springframework.amqp.AmqpException ex) {

        log.error("RabbitMQ error — failed to publish task: {}", ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(buildErrorResponse(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Message Broker Unavailable",
                        "Task could not be queued. Please retry in a moment."
                ));
    }

    /**
     * Catch-all handler — last resort for any unhandled exception.
     *
     * IMPORTANT: NEVER expose exception.getMessage() directly in the response
     * on this handler. Stack traces and internal error messages are a security
     * risk — they reveal implementation details to attackers.
     *
     * Log the full exception for engineers. Return a generic message to the client.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleAllOtherExceptions(
            Exception ex, WebRequest request) {

        // Log the full stack trace — this is what engineers look at
        log.error("Unhandled exception on request [{}]: {}",
                request.getDescription(false), ex.getMessage(), ex);

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(buildErrorResponse(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "Internal Server Error",
                        "An unexpected error occurred. Please contact support."
                ));
    }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidJson(
            HttpMessageNotReadableException ex) {

        log.warn("Invalid request body: {}", ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(buildErrorResponse(
                        HttpStatus.BAD_REQUEST,
                        "Invalid Request",
                        "Invalid value provided. Check 'type' field — valid values: EMAIL, REPORT, NOTIFICATION"
                ));
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<Map<String, Object>> handleRateLimitExceeded(RateLimitExceededException ex) {
        log.warn("Rate limit exceeded for client {}", ex.getClientKey());
        Map<String, Object> body = buildErrorResponse(
                HttpStatus.TOO_MANY_REQUESTS,
                "Rate Limit Exceeded",
                String.format("Too many requests. Retry after %d seconds.", ex.getRetryAfterSeconds())
        );
        body.put("retryAfterSeconds", ex.getRetryAfterSeconds());
        return ResponseEntity
                .status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(body);
    }
}
