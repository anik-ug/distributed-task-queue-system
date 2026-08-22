#!/usr/bin/env bash

set -euo pipefail

PRODUCER_URL="${PRODUCER_URL:-http://localhost:8080/api/tasks}"
TASK_COUNT="${TASK_COUNT:-12}"
PAUSE_SECONDS="${PAUSE_SECONDS:-1}"

echo "Submitting ${TASK_COUNT} demo tasks to ${PRODUCER_URL}"
echo "Run this in another terminal to watch worker distribution:"
echo "  docker compose logs -f task-worker"
echo

for i in $(seq 1 "$TASK_COUNT"); do
  case $((i % 3)) in
    0)
      task_type="EMAIL"
      payload="{\"to\":\"user${i}@example.com\",\"subject\":\"Demo email ${i}\"}"
      ;;
    1)
      task_type="REPORT"
      payload="{\"reportType\":\"MONTHLY_SALES\",\"requestedBy\":\"demo-user\"}"
      ;;
    *)
      task_type="NOTIFICATION"
      payload="{\"userId\":\"user-${i}\",\"channel\":\"PUSH\",\"message\":\"Demo notification ${i}\"}"
      ;;
  esac

  response=$(curl -s -X POST "$PRODUCER_URL" \
    -H "Content-Type: application/json" \
    -d "{\"type\":\"${task_type}\",\"payload\":${payload},\"priority\":0,\"maxRetries\":3}")

  echo "[$i/$TASK_COUNT] ${task_type} -> ${response}"
  sleep "$PAUSE_SECONDS"
done

echo
echo "Demo tasks submitted. Watch the logs to see different workerIds processing different messages."