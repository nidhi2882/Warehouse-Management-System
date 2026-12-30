package com.storesync.auth;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class LoginRateLimiter {

    private static final int MAX_FAILURES = 5;
    private static final long WINDOW_SECONDS = 15 * 60L;

    private final Map<String, Deque<Long>> emailFailures = new ConcurrentHashMap<>();
    private final Map<String, Deque<Long>> ipFailures = new ConcurrentHashMap<>();

    public boolean isBlocked(String email, String clientIp) {
        long now = Instant.now().getEpochSecond();
        return countRecent(emailFailures, email, now) >= MAX_FAILURES
                || countRecent(ipFailures, clientIp, now) >= MAX_FAILURES;
    }

    public void recordFailure(String email, String clientIp) {
        long now = Instant.now().getEpochSecond();
        addFailure(emailFailures, email, now);
        addFailure(ipFailures, clientIp, now);
    }

    public void clearEmail(String email) {
        if (email != null) {
            emailFailures.remove(email);
        }
    }

    public void clearAll() {
        emailFailures.clear();
        ipFailures.clear();
    }

    private int countRecent(Map<String, Deque<Long>> store, String key, long now) {
        if (key == null || key.isBlank()) {
            return 0;
        }
        Deque<Long> timestamps = store.get(key);
        if (timestamps == null) {
            return 0;
        }
        synchronized (timestamps) {
            evictExpired(timestamps, now);
            return timestamps.size();
        }
    }

    private void addFailure(Map<String, Deque<Long>> store, String key, long now) {
        if (key == null || key.isBlank()) {
            return;
        }
        Deque<Long> timestamps = store.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            evictExpired(timestamps, now);
            timestamps.addLast(now);
        }
    }

    private void evictExpired(Deque<Long> timestamps, long now) {
        long cutoff = now - WINDOW_SECONDS;
        while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
            timestamps.removeFirst();
        }
    }
}
