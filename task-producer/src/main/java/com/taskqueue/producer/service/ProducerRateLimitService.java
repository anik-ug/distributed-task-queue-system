package com.taskqueue.producer.service;

import com.taskqueue.producer.exception.RateLimitExceededException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class ProducerRateLimitService {

    private final Map<String, WindowState> windows = new ConcurrentHashMap<>();

    @Value("${taskqueue.api.rate-limit.max-requests-per-minute:30}")
    private int maxRequestsPerWindow;

    @Value("${taskqueue.api.rate-limit.window-ms:60000}")
    private long windowMs;

    public void assertAllowed(String clientKey) {
        long now = System.currentTimeMillis();
        WindowState windowState = windows.computeIfAbsent(clientKey, key -> new WindowState(now));

        synchronized (windowState) {
            if (now - windowState.windowStartMs >= windowMs) {
                windowState.windowStartMs = now;
                windowState.requestCount = 0;
            }

            if (windowState.requestCount >= maxRequestsPerWindow) {
                long retryAfterSeconds = Math.max(1, (windowMs - (now - windowState.windowStartMs)) / 1000);
                throw new RateLimitExceededException(clientKey, retryAfterSeconds);
            }

            windowState.requestCount++;
        }
    }

    private static final class WindowState {
        private long windowStartMs;
        private int requestCount;

        private WindowState(long windowStartMs) {
            this.windowStartMs = windowStartMs;
            this.requestCount = 0;
        }
    }
}