package com.taskqueue.producer.enums;

/**
 * TaskType — defines what kind of work a task represents.
 *
 * Using an enum instead of String gives us:
 *   • Compile-time safety — typos caught at build time, not runtime
 *   • Validation built in — invalid types rejected automatically
 *   • Clear routing logic — each type maps to a specific RabbitMQ queue
 *
 * Stored in MySQL as VARCHAR(50) via @Enumerated(EnumType.STRING).
 * Always use STRING (not ORDINAL) — if you reorder enum values,
 * ORDINAL breaks because the numbers shift. STRING is resilient.
 */
public enum TaskType {

    EMAIL,          // Send transactional or marketing emails
    REPORT,         // Generate PDF/Excel reports
    NOTIFICATION    // Send push notifications or SMS
}