package com.taskqueue.worker.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * TaskMessage - RabbitMQ se aane wala message ka DTO
 *
 * 💡 WHY THIS CLASS?
 * Producer ne JSON serialize karke bheja tha.
 * Worker JSON deserialize karke is class mein convert karega.
 * @JsonIgnoreProperties(ignoreUnknown = true) ensure karta hai ki
 * future mein producer naye fields add kare toh worker crash na ho.
 * Yeh BACKWARD COMPATIBILITY ka principle hai.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)  // Forward compatibility
public class TaskMessage {

    private String taskId;
    @JsonAlias({"taskType"})
    private String type;               // EMAIL, REPORT, NOTIFICATION
    private String payload;            // Actual task data (JSON string)
    private Integer priority;          // 1-10
    private Integer maxRetries;        // Maximum retry attempts
    @JsonAlias({"currentRetryCount"})
    private Integer retryCount;        // Current attempt number
    private String correlationId;      // Tracing ke liye unique ID
    private LocalDateTime createdAt;
    private LocalDateTime scheduledAt;
    private Map<String, Object> metadata; // Extra flexible data

    /**
     * Retry eligible hai ya nahi check karta hai
     */
    public boolean isRetryEligible() {
        int maxAttempts = maxRetries != null ? maxRetries : 3;
        int currentAttempt = retryCount != null ? retryCount : 0;
        return currentAttempt < maxAttempts;
    }

    /**
     * Next retry count return karta hai
     */
    public int getNextRetryCount() {
        return retryCount != null ? retryCount + 1 : 1;
    }
}
