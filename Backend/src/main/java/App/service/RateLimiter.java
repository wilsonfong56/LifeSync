package App.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory limits that protect the free LLM quota and the free database: messages per owner and
 * per IP per hour, a total per day across everyone, new demo sessions per IP per hour and per day
 * in total, and applied changes per owner and per IP per hour.
 * One instance on a free host, so memory is enough; a restart simply resets the counts.
 */
@Component
public class RateLimiter {

    private static final long HOUR_MS = 3_600_000;

    private final int messagesPerHour;
    private final int messagesPerDayTotal;
    private final int demoSessionsPerHour;
    private final int demoSessionsPerDayTotal;
    private final int changesPerHour;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    private LocalDate day = LocalDate.now(ZoneOffset.UTC);
    private int messagesToday = 0;
    private int demoSessionsToday = 0;

    public RateLimiter(@Value("${lifesync.limits.messages-per-hour}") int messagesPerHour,
                       @Value("${lifesync.limits.messages-per-day-total}") int messagesPerDayTotal,
                       @Value("${lifesync.limits.demo-sessions-per-hour}") int demoSessionsPerHour,
                       @Value("${lifesync.limits.demo-sessions-per-day-total}") int demoSessionsPerDayTotal,
                       @Value("${lifesync.limits.changes-per-hour}") int changesPerHour) {
        this.messagesPerHour = messagesPerHour;
        this.messagesPerDayTotal = messagesPerDayTotal;
        this.demoSessionsPerHour = demoSessionsPerHour;
        this.demoSessionsPerDayTotal = demoSessionsPerDayTotal;
        this.changesPerHour = changesPerHour;
    }

    private void rollDay() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (!today.equals(day)) {
            day = today;
            messagesToday = 0;
            demoSessionsToday = 0;
        }
    }

    public synchronized void checkMessage(String ownerId, String ip) {
        rollDay();
        if (messagesToday >= messagesPerDayTotal) {
            throw new RateLimitException("LifeSync has used up today's free AI quota. Please try again tomorrow.");
        }
        allow("owner:" + ownerId, messagesPerHour, "You've sent a lot of messages. Please wait a bit and try again.");
        allow("ip:" + ip, messagesPerHour * 2, "Too many messages from your network. Please wait a bit.");
        messagesToday++;
    }

    public synchronized void checkDemoSession(String ip) {
        rollDay();
        if (demoSessionsToday >= demoSessionsPerDayTotal) {
            throw new RateLimitException("LifeSync has started as many demos as it can today. Please try again tomorrow.");
        }
        allow("demo:" + ip, demoSessionsPerHour, "Too many new demos from your network. Please wait a bit.");
        demoSessionsToday++;
    }

    /** Applying a change makes no model call but writes to the database, so it has its own limit. */
    public synchronized void checkChange(String ownerId, String ip) {
        allow("change:" + ownerId, changesPerHour, "You've made a lot of changes. Please wait a bit and try again.");
        allow("change-ip:" + ip, changesPerHour * 2, "Too many changes from your network. Please wait a bit.");
    }

    private void allow(String key, int limit, String message) {
        long now = System.currentTimeMillis();
        Deque<Long> times = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!times.isEmpty() && now - times.peekFirst() > HOUR_MS) {
            times.pollFirst();
        }
        if (times.size() >= limit) {
            throw new RateLimitException(message);
        }
        times.addLast(now);
        if (hits.size() > 20_000) {
            hits.entrySet().removeIf(e -> e.getValue().isEmpty() || now - e.getValue().peekLast() > HOUR_MS);
        }
    }
}
