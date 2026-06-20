package com.taskqueue.producer.enums;

/**
 * TaskStatus — the state machine for a task's lifecycle.
 *
 * Valid transitions:
 *   QUEUED → PROCESSING → COMPLETED
 *   QUEUED → PROCESSING → FAILED → QUEUED (retry)
 *   QUEUED → PROCESSING → FAILED → DEAD_LETTER (max retries exhausted)
 *
 * No transition should skip states.
 * The worker is the only component that moves tasks past QUEUED.
 * The producer only ever sets QUEUED on creation.
 */
public enum TaskStatus {

    QUEUED,       // Task saved to DB and published to RabbitMQ — awaiting a worker
    PROCESSING,   // A worker has picked it up and is actively processing
    COMPLETED,    // Successfully processed — terminal state (happy path)
    FAILED,       // Processing failed — may be retried depending on retry_count
    DEAD_LETTER   // Max retries exhausted — moved to Dead Letter Queue — terminal state
}

