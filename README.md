# Distributed Task Queue System

A production-style asynchronous task processing system built with **Java 17, Spring Boot, RabbitMQ, MySQL, Docker, and Maven**.

## Portfolio Case Study

This project demonstrates how a real backend team can build and scale a background job platform for workloads that should not run inside a synchronous HTTP request.

Instead of making clients wait for operations such as email delivery, report generation, or notification processing, the Producer Service accepts the request, stores the task in MySQL, and publishes a message to RabbitMQ. Worker services then consume and process the task asynchronously.

The result is a realistic distributed system demonstrating **queue-based decoupling, asynchronous processing, manual acknowledgements, retries, dead-letter handling, worker scaling, Dockerized deployment, idempotency, rate limiting, and priority-based processing**.

## Tech Stack

- Java 17
- Spring Boot
- RabbitMQ
- MySQL
- Docker and Docker Compose
- Maven
- Spring Data JPA / Hibernate
- REST APIs

## Architecture Summary

- The Producer Service exposes REST APIs for task submission and status checks.
- RabbitMQ buffers background work and routes messages to the appropriate queues.
- Multiple Worker Service instances consume tasks concurrently.
- MySQL stores task state, retry metadata, and audit logs.
- Docker Compose orchestrates the complete stack locally.

## What This Project Demonstrates

- REST-based task submission through a Producer Service
- Asynchronous processing through RabbitMQ
- Multiple worker instances consuming from the same queue
- Shared MySQL persistence for task state and audit logs
- Manual message acknowledgements
- Retry handling with backoff
- Dead-letter queue handling
- Horizontal worker scaling
- Idempotent task submission
- API rate limiting
- RabbitMQ priority queues
- Dockerized local environment

## How To Read This README

The phases below follow the implementation order of the project:

- Phase 1 covers the Producer Service and RabbitMQ publishing.
- Phase 2 covers Worker Service consumption and task persistence.
- Phase 3 covers multi-worker load balancing.
- Phase 4 covers retries and dead-letter handling.
- Phase 5 covers Dockerized deployment.
- Phase 6 covers idempotency, rate limiting, and priority queues.

---

# Phase 1: Producer Service

This phase builds the REST entry point for the system.

Clients submit tasks to the Producer Service. The producer validates the request, saves the task in MySQL, and publishes a message to RabbitMQ.

### What We Built

- `POST /api/tasks` to submit EMAIL, REPORT, and NOTIFICATION jobs
- DTO-based request validation
- Clean validation error responses
- Task persistence with `QUEUED` status in MySQL
- UUID-based task identification
- RabbitMQ publishing through a direct exchange
- Routing keys for task-specific queues

### Why It Is Needed

- Separates the public API from the background processing layer.
- Gives the client an immediate `202 Accepted` response instead of blocking until the task finishes.
- Prevents slow background operations from blocking HTTP requests.
- Persists the task before asynchronous processing begins.
- Provides a reliable source of truth for task state.

### How It Works Internally

1. The controller receives a validated JSON request.
2. The service creates a task with a UUID and `QUEUED` status.
3. The task is persisted in MySQL.
4. The producer publishes a compact task message to RabbitMQ.
5. RabbitMQ routes the message to the correct queue using the routing key.

### Interview Angle

- Direct exchanges provide simple and predictable routing for task-specific queues.
- The producer follows a thin-controller architecture with business logic in the service layer.
- The architecture separates request handling from background processing.
- This pattern is commonly used for email delivery, report generation, notifications, and background jobs.

---

# Phase 2: Worker Service

This phase adds the asynchronous processing layer.

Worker services listen to RabbitMQ queues, process tasks in the background, and update the shared MySQL state.

### What We Built

- `@RabbitListener` consumers for EMAIL, REPORT, and NOTIFICATION queues
- Processor classes for different task types
- Simulated processing delays and failure scenarios
- Manual message acknowledgements
- Success and failure handling
- Task status updates
- Audit logs in MySQL

### Why It Is Needed

- Decouples slow work from the REST API.
- Allows multiple workers to process tasks concurrently.
- Improves throughput and resilience.
- Provides persistent visibility into task progress and failures.

### How It Works Internally

1. RabbitMQ delivers a queued task to an available worker.
2. The worker marks the task as `PROCESSING`.
3. The appropriate processor performs the task.
4. If processing succeeds, the worker acknowledges the message.
5. If processing fails, the worker records the failure and triggers the retry or DLQ flow.
6. The task row and audit logs record the task lifecycle.

### Interview Angle

- RabbitMQ provides asynchronous communication and workload distribution.
- Manual ACKs make message processing explicit.
- Successful messages are acknowledged only after processing completes.
- Failed messages can enter the retry or dead-letter flow.
- Shared task state and audit logs make distributed failures easier to debug.

---

# Phase 3: Load Balancing Demo

This phase demonstrates how RabbitMQ distributes work across multiple worker containers.

### How It Works

1. The producer accepts a task over REST and stores it in MySQL.
2. The producer publishes the task to RabbitMQ.
3. RabbitMQ delivers queued messages to available worker consumers.
4. Each worker logs its own `workerId`.
5. Multiple worker containers process tasks concurrently.
6. With `prefetch-count: 1`, RabbitMQ limits the number of unacknowledged messages assigned to each worker, helping achieve fairer dispatch.

### Run the Demo

1. Start the stack:

```bash
docker compose up --build -d
```

2. Scale workers to three instances:

```bash
docker compose up --scale task-worker=3 -d
```

3. Submit a burst of demo tasks:

```bash
chmod +x scripts/phase3-load-balancing-demo.sh
./scripts/phase3-load-balancing-demo.sh
```

4. Watch worker logs:

```bash
docker compose logs -f task-worker
```

### What to Look For

- Different `workerId` values in the logs
- Tasks being processed by different worker containers
- Concurrent task processing
- Improved throughput compared with a single worker

---

# Phase 4: Retry and DLQ

Failed tasks are not immediately requeued.

Instead, retryable failures are republished to a dedicated retry exchange. The retry queue uses message TTL and dead-lettering to delay the next processing attempt.

This provides delayed retries without requiring RabbitMQ's delayed-message plugin.

### Failure Flow

1. A worker throws an exception while processing a task.
2. The worker records the failure in MySQL and `task_logs`.
3. If retries remain, the worker republishes the task to the retry exchange.
4. The retry message waits in the retry queue until its TTL expires.
5. RabbitMQ routes the expired message back to the main exchange.
6. The message is routed back to the original task queue.
7. If retries are exhausted, the message is sent to the DLQ.
8. The task status becomes `DEAD_LETTER`.

### Retry Configuration

The retry delay is calculated using configuration such as:

- `initial-delay-ms`
- `multiplier`
- Maximum retry count

This provides an exponential backoff strategy for retryable failures.

### Why This Is Better Than Immediate Requeue

- Avoids hot-loop retries that continuously consume worker resources.
- Gives downstream dependencies time to recover.
- Reduces unnecessary load on the system.
- Preserves failure history in MySQL and application logs.
- Provides predictable retry behavior.

### What to Demo

- Run one worker instance.
- Submit several tasks using the built-in failure scenarios.
- Watch the worker logs for retry and failure events.
- Open RabbitMQ Management UI.
- Inspect the retry queues and DLQ depth.

Look for events such as:

```text
FAILED
RETRY_SCHEDULED
DEAD_LETTERED
```

---

# Phase 5: Dockerized Stack

The entire system runs with Docker Compose:

- MySQL
- RabbitMQ
- Producer Service
- Worker Service(s)

### Start Everything

```bash
chmod +x scripts/phase5-up.sh
./scripts/phase5-up.sh
```

By default, the script starts three worker replicas.

To change the number of worker replicas:

```bash
WORKER_REPLICAS=5 ./scripts/phase5-up.sh
```

### What Docker Compose Does

- Starts MySQL and initializes the schema from `init.sql`.
- Starts RabbitMQ with the Management UI.
- Builds the Producer and Worker images from their Dockerfiles.
- Waits for healthy dependencies before starting application services.
- Allows worker services to scale horizontally.
- Provides a reproducible local development environment.

### Useful Commands

View running containers:

```bash
docker compose ps
```

View Producer logs:

```bash
docker compose logs -f task-producer
```

View Worker logs:

```bash
docker compose logs -f task-worker
```

Stop the stack:

```bash
docker compose down
```

Scale workers:

```bash
docker compose up --scale task-worker=5 -d
```

### Why This Matters

Docker Compose makes the entire distributed system reproducible.

Developers can start MySQL, RabbitMQ, the Producer Service, and multiple Worker Services without manually installing and configuring each dependency.

The same containerized structure also provides a foundation for CI/CD and production-style deployments.

---

# Phase 6: Advanced Backend Engineering

The Producer Service includes three production-style controls commonly used in distributed backend systems:

1. Idempotency
2. Rate Limiting
3. Priority Queues

## Idempotency

Each task request can include an `idempotencyKey`.

If the same key is submitted again, the API returns the existing task instead of creating a duplicate task or publishing another message.

### Example

```json
{
  "type": "EMAIL",
  "payload": "{\"to\":\"user@example.com\",\"subject\":\"Welcome\"}",
  "priority": 8,
  "maxRetries": 3,
  "idempotencyKey": "welcome-email-user-123"
}
```

### Why Idempotency Matters

Clients may retry requests because of:

- Network failures
- Request timeouts
- Frontend retries
- Mobile connectivity issues
- Temporary server errors

Without idempotency, the same logical request could produce duplicate side effects.

For example:

```text
Client
  │
  ├── Request ───────► Producer
  │
  │     Network Timeout
  │
  └── Retry ─────────► Producer
```

The idempotency key allows the backend to recognize both requests as the same logical operation.

---

# Rate Limiting

The Producer Service applies a simple fixed-window rate limit based on client IP.

When the configured limit is exceeded, the API returns:

```http
429 Too Many Requests
```

### Example Response

```json
{
  "timestamp": "2026-08-22T12:00:00",
  "status": 429,
  "error": "Rate Limit Exceeded",
  "message": "Too many requests. Retry after 60 seconds.",
  "retryAfterSeconds": 60
}
```

### Why Rate Limiting Matters

Rate limiting:

- Protects the REST API from accidental traffic bursts.
- Prevents noisy clients from overwhelming the Producer Service.
- Helps maintain predictable system performance.
- Provides clients with a clear `429 Too Many Requests` response.

---

# Priority Queues

RabbitMQ message priorities allow higher-priority tasks to be processed before lower-priority tasks that are waiting in the queue.

The Producer Service sets the RabbitMQ message priority using the task's `priority` field.

### Example

```json
{
  "type": "REPORT",
  "payload": "{\"reportId\":\"monthly-sales\"}",
  "priority": 8,
  "maxRetries": 3
}
```

A higher priority gives the task preference while it is waiting in the queue.

---

# API Examples

## Create a Task

```bash
curl -X POST http://localhost:8080/api/tasks \
  -H "Content-Type: application/json" \
  -d '{
    "type": "EMAIL",
    "payload": "{\"to\":\"user@example.com\",\"subject\":\"Welcome\"}",
    "priority": 8,
    "maxRetries": 3,
    "idempotencyKey": "welcome-email-user-123"
  }'
```

## Duplicate Submission

Submitting the same request with the same `idempotencyKey` returns the existing task instead of creating a duplicate task.

## Check Task Status

```bash
curl http://localhost:8080/api/tasks/{taskId}
```

## Example Rate-Limit Response

```json
{
  "timestamp": "2026-08-22T12:00:00",
  "status": 429,
  "error": "Rate Limit Exceeded",
  "message": "Too many requests. Retry after 60 seconds.",
  "retryAfterSeconds": 60
}
```

---

# Postman Collection

The project includes a Postman collection and environment for testing the APIs.

Import the following files into Postman:

```text
postman/
├── DistributedTaskQueueSystem.postman_collection.json
└── DistributedTaskQueueSystem.postman_environment.json
```

The collection includes:

- Task submission for EMAIL
- Task submission for REPORT
- Task submission for NOTIFICATION
- Idempotency duplicate submission
- Worker health check
- Task log inspection
- Rate-limit burst demo

---

## Project Structure

```text
distributed-task-queue-system/
│
├── task-producer/
│   ├── src/
│   │   ├── controller/
│   │   ├── service/
│   │   ├── repository/
│   │   ├── entity/
│   │   ├── dto/
│   │   ├── config/
│   │   ├── exception/
│   │   └── ...
│   ├── Dockerfile
│   └── pom.xml
│
├── task-worker/
│   ├── src/
│   │   ├── consumer/
│   │   ├── processor/
│   │   ├── service/
│   │   ├── repository/
│   │   ├── entity/
│   │   ├── config/
│   │   └── ...
│   ├── Dockerfile
│   └── pom.xml
│
├── scripts/
│   ├── phase3-load-balancing-demo.sh
│   └── phase5-up.sh
│
├── postman/
│   ├── DistributedTaskQueueSystem.postman_collection.json
│   └── DistributedTaskQueueSystem.postman_environment.json
│
├── docker-compose.yml
├── init.sql
├── pom.xml
└── README.md

```
# End-to-End Flow

A typical task moves through the system as follows:

```text
POST /api/tasks
       │
       ▼
Request Validation
       │
       ▼
Task persisted in MySQL
       │
       ▼
Task Status = QUEUED
       │
       ▼
Published to RabbitMQ
       │
       ▼
Worker consumes message
       │
       ▼
Task Status = PROCESSING
       │
       ▼
Processor executes task
       │
    ┌──┴────┐
    │       │
 Success   Failure
    │       │
    ▼       ▼
   ACK     Retry
            │
            ▼
       Retry Queue
            │
            ▼
       Main Queue
            │
       ┌────┴────┐
       │         │
   Success      DLQ
                 │
                 ▼
          DEAD_LETTER
```

---

# Key Engineering Concepts Demonstrated

This project demonstrates practical backend engineering concepts including:

- REST API design
- DTO validation
- Layered architecture
- Thin controllers
- Service-layer business logic
- Spring Boot
- Spring Data JPA
- Hibernate
- MySQL persistence
- RabbitMQ exchanges
- RabbitMQ queues
- Routing keys
- Manual message acknowledgements
- Consumer concurrency
- Fair dispatch
- Asynchronous processing
- Retry mechanisms
- Exponential backoff
- Dead-letter queues
- Idempotency
- Rate limiting
- Priority queues
- Audit logging
- Health checks
- Docker
- Docker Compose
- Horizontal worker scaling
- Event-driven architecture

---



# Project Highlights

| Capability | Implementation |
|---|---|
| API Layer | Spring Boot REST APIs |
| Persistence | MySQL + JPA/Hibernate |
| Messaging | RabbitMQ |
| Processing | Asynchronous Workers |
| Scaling | Multiple Worker Containers |
| Reliability | Manual ACK + Retry |
| Failure Handling | Dead-Letter Queue |
| Retry Strategy | TTL + Dead-Lettering |
| Duplicate Protection | Idempotency Keys |
| API Protection | IP-Based Rate Limiting |
| Task Prioritization | RabbitMQ Priority Queues |
| Deployment | Docker Compose |
| Observability | Task Status + Audit Logs |

---

# Repository

[GitHub Repository](https://github.com/anik-ug/distributed-task-queue-system)

---
