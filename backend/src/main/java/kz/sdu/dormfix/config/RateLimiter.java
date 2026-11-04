package kz.sdu.dormfix.config;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sliding-window counter of events per key (kept in memory, per server instance).
 * Used to slow down password guessing and mail flooding. Nothing is stored in the database.
 */
@Component
public class RateLimiter {

    /** Upper bound on remembered keys, so a flood of random e-mail addresses cannot fill the memory. */
    private static final int MAX_KEYS = 50_000;

    private final Map<String, Deque<Long>> events = new ConcurrentHashMap<>();

    long now() {
        return System.currentTimeMillis();
    }

    /** Seconds until one more event is allowed for {@code key}; 0 while fewer than {@code max} happened in the window. */
    public long retryAfterSeconds(String key, int max, Duration window) {
        Deque<Long> q = events.get(key);
        if (q == null) return 0;
        synchronized (q) {
            prune(q, window);
            if (q.size() < max) return 0;
            long free = q.peekFirst() + window.toMillis() - now();
            return Math.max(1, (free + 999) / 1000);
        }
    }

    public void record(String key, Duration window) {
        if (events.size() > MAX_KEYS) purge(window);
        Deque<Long> q = events.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            prune(q, window);
            q.addLast(now());
        }
    }

    public void clear(String key) {
        events.remove(key);
    }

    private void prune(Deque<Long> q, Duration window) {
        long limit = now() - window.toMillis();
        while (!q.isEmpty() && q.peekFirst() < limit) q.removeFirst();
    }

    private void purge(Duration window) {
        events.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                prune(e.getValue(), window);
                return e.getValue().isEmpty();
            }
        });
        if (events.size() > MAX_KEYS) events.clear();
    }
}
