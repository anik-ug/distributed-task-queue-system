# Distributed Task Queue System

A production-style asynchronous task processing system built with Java 17, Spring Boot, RabbitMQ, MySQL, Docker, and Maven.

## Portfolio Case Study

This project was designed to demonstrate how a real backend team might build and scale a background job platform for work that should not run inside a synchronous HTTP request. Instead of making clients wait for email sending, report generation, or notification delivery, the producer accepts the request, stores it in MySQL, and places it on RabbitMQ for worker services to process asynchronously.

The result is a small but realistic distributed system that shows queue-based decoupling, manual acknowledgements, retries, dead-letter handling, worker scaling, Dockerized deployment, and production-style API controls like idempotency, rate limiting, and priority support.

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

- The producer exposes REST APIs for task submission and status checks.
- RabbitMQ buffers work and routes messages to the right queue.
- Multiple worker instances consume tasks concurrently.
- MySQL stores task state, retry metadata, and audit logs.
- Docker Compose runs the full stack locally with one command.

## What This Project Demonstrates

- REST-based task submission through a producer service
- Asynchronous processing through RabbitMQ queues
- Multiple worker instances consuming from the same queue
- Shared MySQL persistence for task state and audit logs
- Manual acknowledgements, retries, and DLQ-ready design
- Dockerized local environment for portfolio and interview demos

## How To Read This README

The phases below follow the implementation order of the project:

- Phase 1 covers the producer API and queue publishing.
- Phase 2 covers worker consumption and task persistence.
- Phase 3 covers multi-worker load balancing.
- Phase 4 covers retries and dead-letter handling.
- Phase 5 covers Dockerized deployment.
- Phase 6 covers idempotency, rate limiting, and priority queues.

## Phase 1: Producer Service

This phase builds the REST entry point for the system. Clients submit tasks to the producer, the producer validates the request, saves the task in MySQL, and publishes a message to RabbitMQ.

### What We Built

- `POST /api/tasks` to submit EMAIL, REPORT, and NOTIFICATION jobs
- DTO-based request validation with clean error responses
- Task persistence with `QUEUED` status in MySQL
- RabbitMQ publishing through a direct exchange and routing keys

### Why It Is Needed

- It separates the public API from the background processing layer.
- It gives the client an immediate `202 Accepted` response instead of blocking until work finishes.
- It makes task submission reliable because the task is recorded before it is handed to the queue.

### How It Works Internally

1. The controller receives a validated JSON request.
2. The service creates a task row with a UUID and `QUEUED` status.
3. The producer publishes a compact task message to RabbitMQ.
4. RabbitMQ routes the message to the correct queue based on task type.

### Interview Angle

- Direct exchanges are a simple and common routing model for task-specific queues.
- The producer follows the thin-controller, fat-service pattern.
- This is the same basic shape used in systems that queue emails, reports, notifications, and background jobs.

## Phase 2: Worker Service

This phase adds the asynchronous processing layer. Worker services listen to RabbitMQ queues, process tasks in the background, and update the shared MySQL state.

### What We Built

- `@RabbitListener` consumers for EMAIL, REPORT, and NOTIFICATION queues
- Processor classes that simulate real work with delays and failure scenarios
- Manual acknowledgements with success and failure paths
- Task status updates and audit logs in MySQL

### Why It Is Needed

- It decouples slow work from the REST API.
- It lets multiple workers share the same queue for throughput and resilience.
- It gives you persistent visibility into task progress and failures.

### How It Works Internally

1. RabbitMQ delivers a queued task to an available worker.
2. The worker marks the task `PROCESSING`.
3. The processor performs the work and may succeed or fail.
4. The worker ACKs the message on success or schedules a retry / DLQ path on failure.
5. The task row and task logs record the complete lifecycle.

### Interview Angle

- RabbitMQ gives you load distribution and backpressure handling.
- Manual ACKs prevent message loss and make failure handling explicit.
- Shared task state plus audit logs is a practical pattern for debugging distributed workflows.

## Phase 3: Load Balancing Demo

This phase demonstrates how RabbitMQ distributes work across multiple worker containers.

### How It Works

1. The producer accepts a task over REST and stores it in MySQL.
2. The producer publishes the task to RabbitMQ using a direct exchange.
3. RabbitMQ delivers queued messages to available worker consumers.
4. Each worker logs its own `workerId`, so you can see which container processed which task.
5. With `prefetch-count: 1`, RabbitMQ keeps dispatch fair and avoids one worker hoarding messages.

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
- Tasks spread across more than one worker container
- Faster overall processing compared with a single worker instance

## Phase 4: Retry and DLQ

Failed tasks are no longer requeued immediately. The worker now republishs retryable failures into a dedicated retry exchange, where they sit in a retry queue until their message TTL expires. After expiry, RabbitMQ dead-letters the message back to the main task exchange, which creates an exponential backoff effect without needing the delayed-message plugin.

### Failure Flow

1. A worker throws an exception while processing a task.
2. The worker records the failure in MySQL and `task_logs`.
3. If retries remain, the worker republishes the task to the retry exchange with a delay based on `initial-delay-ms` and `multiplier`.
4. When the retry message expires, RabbitMQ routes it back to the original queue.
5. If retries are exhausted, the message is sent to the DLQ and the task status becomes `DEAD_LETTER`.

### Why This Is Better Than Immediate Requeue

- It avoids hot-loop retries that hammer the same worker.
- It gives the downstream dependency time to recover.
- It keeps failure history visible in the database and logs.
- It mirrors a common production pattern used in task processors and job runners.

### What to Demo

- Temporarily keep one worker running.
- Submit several tasks with the built-in random failure processors.
- Watch the logs for `RETRY_SCHEDULED`, `FAILED`, and eventually `DEAD_LETTERED` events.
- Open RabbitMQ Management UI and inspect the retry queues and DLQ depth.

## Phase 5: Dockerized Stack

The entire system runs with Docker Compose: MySQL, RabbitMQ, the producer service, and one or more worker containers.

### Start Everything

```bash
chmod +x scripts/phase5-up.sh
./scripts/phase5-up.sh
```

By default, the script starts three worker replicas. To change that, set `WORKER_REPLICAS`:

```bash
WORKER_REPLICAS=5 ./scripts/phase5-up.sh
```

### What Docker Compose Does

- Brings up MySQL and initializes the schema from `init.sql`.
- Starts RabbitMQ with the management UI.
- Builds the producer and worker images from their local Dockerfiles.
- Waits for healthy dependencies before starting the app services.
- Lets you scale workers horizontally with `--scale task-worker=N`.

### Useful Commands

```bash
docker compose logs -f task-producer
docker compose logs -f task-worker
docker compose ps
docker compose down
```

### Why This Matters

This is the deployment model you want to show in a portfolio project: the same code can run locally, in CI, or in a small production-style environment without changing the application logic.

## Phase 6: Advanced Backend Engineering

The producer now includes three production-style controls that are common in real backend systems.

### Idempotency

Each task request must include an `idempotencyKey`. If the same key is submitted again, the API returns the existing task instead of creating a duplicate row or publishing a second message.

Why this matters:

- Clients retry requests when networks fail.
- Mobile apps and frontend code often resubmit the same form.
- Without idempotency, you can charge users twice, send duplicate emails, or generate duplicate reports.

### Rate Limiting

The producer applies a simple fixed-window rate limit per client IP. This protects the REST API from accidental bursts and gives you a clean `429 Too Many Requests` response instead of letting the system degrade.

### Priority Queues

The RabbitMQ queues now support message priority, and the producer sets the RabbitMQ message priority from the task `priority` field. Higher-priority tasks are processed before lower-priority ones when they are waiting in the queue.

### API Examples

Create a task:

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

Duplicate submission with the same `idempotencyKey` returns the existing task instead of creating a new one.

Example `429` response:

```json
{
  "timestamp": "2026-08-22T12:00:00",
  "status": 429,
  "error": "Rate Limit Exceeded",
  "message": "Too many requests. Retry after 60 seconds.",
  "retryAfterSeconds": 60
}
```

### Interview Talking Points

- Idempotency protects against duplicate side effects in distributed systems.
- Rate limiting protects the entry point and keeps noisy clients from overwhelming shared infrastructure.
- Priority queues let you favor urgent business work without creating a separate service path.
- Together with retries, DLQ, and multi-worker consumers, this is a realistic small-scale event-driven backend.

### How To Present This In Interviews

Use this structure when explaining the project:

1. Start with the problem: synchronous APIs do not scale well for slow or failure-prone work like emails, reports, and notifications.
2. Explain the architecture: the producer accepts requests, RabbitMQ buffers work, workers process tasks asynchronously, and MySQL stores the source of truth.
3. Highlight reliability: idempotency prevents duplicates, retries handle transient failures, DLQ captures permanent failures, and manual ACKs keep message handling explicit.
4. Show scaling: multiple worker containers can consume from the same queue, and RabbitMQ distributes work across them.
5. Finish with production details: Docker Compose, health checks, audit logs, rate limiting, and priority support make the project portfolio-ready.

### One-Minute Summary

"I built a distributed task queue system using Spring Boot, RabbitMQ, MySQL, and Docker. The producer exposes REST APIs for submitting tasks, the worker service processes them asynchronously, and MySQL tracks task state and audit logs. I added retries with backoff, DLQ handling, idempotency, rate limiting, and priority queues so the system behaves like a real production backend rather than a demo."

### Postman Collection

Import [postman/DistributedTaskQueueSystem.postman_collection.json](postman/DistributedTaskQueueSystem.postman_collection.json) and [postman/DistributedTaskQueueSystem.postman_environment.json](postman/DistributedTaskQueueSystem.postman_environment.json) into Postman.

The collection includes:

- Task submission requests for EMAIL, REPORT, and NOTIFICATION
- An idempotency duplicate submission example
- A worker health check request
- A task log inspection request
- A rate-limit burst demo request

## API Example

Submit a task:

```bash
curl -X POST http://localhost:8080/api/tasks \
  -H "Content-Type: application/json" \
  -d '{
    "type": "EMAIL",
    "payload": "{\"to\":\"user@example.com\",\"subject\":\"Welcome\"}",
    "priority": 0,
    "maxRetries": 3
  }'
```

Check task status:

```bash
curl http://localhost:8080/api/tasks/{taskId}
```

## Interview Angle

This project shows event-driven backend design, queue-based decoupling, fair dispatch, containerized deployment, shared-state persistence, and failure handling. It is a good portfolio example because it mirrors patterns used in real systems for email delivery, report generation, and job orchestration.