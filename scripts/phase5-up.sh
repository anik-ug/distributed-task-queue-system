#!/usr/bin/env bash

set -euo pipefail

WORKER_REPLICAS="${WORKER_REPLICAS:-3}"

echo "Starting the distributed task queue stack..."
echo "Worker replicas: ${WORKER_REPLICAS}"

docker compose up --build -d
docker compose up --scale task-worker="${WORKER_REPLICAS}" -d

echo
echo "Stack is running. Useful endpoints:"
echo "  Producer API: http://localhost:8080"
echo "  Worker health: http://localhost:8081/api/worker/health"
echo "  RabbitMQ UI: http://localhost:15672 (guest / guest)"
echo
echo "Watch logs with: docker compose logs -f task-producer task-worker"