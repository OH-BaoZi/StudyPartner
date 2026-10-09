package demo16.backend.security;

import demo16.backend.common.TooManyRequestsException;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RequestRateLimiter {
    private final ConcurrentHashMap<String, Deque<Long>> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    public RequestRateLimiter() {
        this(Clock.systemUTC());
    }

    RequestRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public void requirePermit(String key, int maxRequests, long windowMillis) {
        long now = clock.millis();
        Deque<Long> timestamps = attempts.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= now - windowMillis) {
                timestamps.removeFirst();
            }
            if (timestamps.size() >= maxRequests) {
                throw new TooManyRequestsException("请求过于频繁，请稍后再试");
            }
            timestamps.addLast(now);
        }
    }
}
