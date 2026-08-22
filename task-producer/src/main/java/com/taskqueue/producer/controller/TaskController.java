package com.taskqueue.producer.controller;

import com.taskqueue.producer.dto.TaskRequest;
import com.taskqueue.producer.dto.TaskSubmissionResult;
import com.taskqueue.producer.dto.TaskResponse;
import com.taskqueue.producer.service.TaskService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;

/**
 * TaskController — the REST API layer. Thin by design.
 *
 * CONTROLLER RESPONSIBILITIES (and ONLY these):
 *   1. Map HTTP methods to Java methods (@PostMapping, @GetMapping)
 *   2. Trigger @Valid validation on request bodies
 *   3. Call the appropriate service method
 *   4. Return the correct HTTP status code
 *
 * WHAT CONTROLLERS MUST NEVER DO:
 *   • Business logic (if statements about task state, calculations)
 *   • Database access (no repository calls here)
 *   • Exception handling (that's GlobalExceptionHandler's job)
 *   • UUID generation (service layer's responsibility)
 *
 * This is the "thin controller, fat service" pattern.
 * If your controller has more than ~30 lines of logic, something's wrong.
 *
 * @RestController = @Controller + @ResponseBody
 * Every method return value is automatically serialized to JSON.
 *
 * @RequestMapping("/api/tasks") — all endpoints in this controller
 * are prefixed with /api/tasks. Industry standard: /api/v1/tasks for versioning.
 * We'll add versioning in Phase 6.
 */
@RestController
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
@Slf4j
public class TaskController {

    private final TaskService taskService;

    /**
     * POST /api/tasks — Submit a new task.
     *
     * Returns HTTP 202 Accepted (NOT 200 OK).
     *
     * WHY 202 ACCEPTED?
     * HTTP semantics matter. Status codes communicate intent:
     *   200 OK         → Request processed completely. Done.
     *   201 Created    → Resource created. The thing exists now.
     *   202 Accepted   → Request received and will be processed, but
     *                    processing is NOT complete yet.
     *
     * Since our task processing is asynchronous (a worker will do it later),
     * 202 is the semantically correct response. It tells the client:
     * "We got your request and queued it. Check back later."
     *
     * Most junior developers return 200 for everything. Using 202 correctly
     * is a signal that you understand HTTP and async architectures.
     *
     * @Valid triggers Bean Validation on TaskRequest.
     * If validation fails → MethodArgumentNotValidException → GlobalExceptionHandler → 400
     */
    @PostMapping
        public ResponseEntity<TaskResponse> createTask(@Valid @RequestBody TaskRequest request,
                               HttpServletRequest httpRequest) {
        log.info("Received task creation request: type={}, priority={}",
                request.getType(), request.getPriority());

        String clientKey = resolveClientKey(httpRequest);
        TaskSubmissionResult result = taskService.createTask(request, clientKey);

        return ResponseEntity
            .status(result.isCreated() ? HttpStatus.ACCEPTED : HttpStatus.OK)
            .body(result.getResponse());
    }

    /**
     * GET /api/tasks/{id} — Check the status of a specific task.
     *
     * Returns 200 OK (the task resource exists and is returned).
     * Returns 404 Not Found if task ID doesn't exist (handled by GlobalExceptionHandler).
     *
     * This is how clients poll for task completion.
     * In Phase 6, we can add Server-Sent Events (SSE) or WebSocket for real-time updates.
     */
    @GetMapping("/{id}")
    public ResponseEntity<TaskResponse> getTask(@PathVariable String id) {
        log.debug("Fetching task status for id={}", id);

        TaskResponse response = taskService.getTask(id);

        return ResponseEntity.ok(response);  // 200 OK
    }

    /**
     * GET /api/tasks — List all tasks.
     *
     * Returns 200 OK with an array.
     * Returns 200 OK with an empty array [] if no tasks exist (not 404).
     *
     * This is a monitoring/admin endpoint. In production:
     *   • Add authentication/authorization (only admins can see all tasks)
     *   • Add pagination: GET /api/tasks?page=0&size=20&sort=createdAt,desc
     *   • Add filtering: GET /api/tasks?status=FAILED&type=EMAIL
     * We'll add filtering in Phase 6.
     *
     * NOTE: Without pagination, this returns ALL tasks. Fine for development,
     * dangerous in production with millions of rows. Always paginate in prod.
     */
    @GetMapping
    public ResponseEntity<List<TaskResponse>> getAllTasks() {
        log.debug("Fetching all tasks");

        List<TaskResponse> tasks = taskService.getAllTasks();

        return ResponseEntity.ok(tasks);
    }

    private String resolveClientKey(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }

        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }

        return request.getRemoteAddr();
    }
}
