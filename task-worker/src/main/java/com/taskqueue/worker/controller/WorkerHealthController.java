package com.taskqueue.worker.controller;

import com.taskqueue.worker.entity.Task;
import com.taskqueue.worker.repository.TaskLogRepository;
import com.taskqueue.worker.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * WorkerHealthController
 *
 * 💡 WHY THIS CONTROLLER?
 * 1. Docker HEALTHCHECK → /api/worker/health ping karega
 * 2. Phase 3 mein: dono workers pe hit karke dekh sakte ho
 *    ki alag alag workerInstanceId aa raha hai — proof of scaling
 * 3. Debugging: task ID deke uska audit trail dekh sakte ho
 *    bina DB mein jaaye
 */
@RestController
@RequestMapping("/api/worker")
@RequiredArgsConstructor
public class WorkerHealthController {

    private final String workerInstanceId;  // WorkerConfig.java se inject
    private final TaskRepository taskRepository;
    private final TaskLogRepository taskLogRepository;

    /**
     * GET /api/worker/health
     * Docker health check + Phase 3 scaling proof
     *
     * Response example:
     * {
     *   "status": "UP",
     *   "workerId": "Aniks-MacBook-a1b2c3d4",  ← har instance ka alag
     *   "port": 8081,
     *   "timestamp": "2024-01-15T10:30:00",
     *   "stats": { "total": 50, "completed": 45, "failed": 3, "dead": 2 }
     * }
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total",      taskRepository.count());
        stats.put("completed",  taskRepository.countByStatus(Task.TaskStatus.COMPLETED));
        stats.put("processing", taskRepository.countByStatus(Task.TaskStatus.PROCESSING));
        stats.put("failed",     taskRepository.countByStatus(Task.TaskStatus.FAILED));
        stats.put("deadLetter", taskRepository.countByStatus(Task.TaskStatus.DEAD_LETTER));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status",    "UP");
        response.put("workerId",  workerInstanceId);   // Phase 3 mein yeh alag alag dikhega
        response.put("timestamp", LocalDateTime.now());
        response.put("stats",     stats);

        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/worker/tasks/{taskId}/logs
     * Kisi bhi task ka pura audit trail dekho
     *
     * Postman se directly call karo — DB mein jaane ki zaroorat nahi
     */
    @GetMapping("/tasks/{taskId}/logs")
    public ResponseEntity<?> getTaskLogs(@PathVariable String taskId) {
        var task = taskRepository.findById(taskId);
        if (task.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        var logs = taskLogRepository.findByTaskIdOrderByCreatedAtAsc(taskId);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("taskId",  taskId);
        response.put("status",  task.get().getStatus());
        response.put("worker",  task.get().getWorkerInstanceId());
        response.put("logCount", logs.size());
        response.put("auditTrail", logs);

        return ResponseEntity.ok(response);
    }
}