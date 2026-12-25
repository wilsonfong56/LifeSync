package App.controller;

import App.auth.Owner;
import App.auth.OwnerResolver;
import App.model.AppEvent;
import App.service.AssistantService;
import App.service.Change;
import App.service.ChangeService;
import App.service.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/event")
public class EventController {

    static final int MAX_MESSAGE_LENGTH = 500;

    private final OwnerResolver owners;
    private final AssistantService assistant;
    private final RateLimiter limiter;
    private final ChangeService changes;

    public EventController(OwnerResolver owners, AssistantService assistant, RateLimiter limiter, ChangeService changes) {
        this.owners = owners;
        this.assistant = assistant;
        this.limiter = limiter;
        this.changes = changes;
    }

    public record ChatRequest(String message) {}

    @GetMapping
    public List<AppEvent> list(@RequestHeader(value = "Authorization", required = false) String auth,
                               @RequestParam(required = false) Instant from,
                               @RequestParam(required = false) Instant to) {
        Owner owner = owners.resolve(auth);
        Instant start = from != null ? from : Instant.now().minus(Duration.ofDays(31));
        Instant end = to != null ? to : start.plus(Duration.ofDays(62));
        if (Duration.between(start, end).toDays() > 100) {
            throw new IllegalArgumentException("Ask for at most 100 days at a time.");
        }
        return assistant.store(owner).list(owner, start, end);
    }

    @PostMapping("/chat")
    public Change.ChatResult chat(@RequestHeader(value = "Authorization", required = false) String auth,
                          @RequestHeader(value = "X-Timezone", required = false) String timezone,
                          @RequestBody ChatRequest request, HttpServletRequest http) {
        Owner owner = owners.resolve(auth);
        String message = request == null || request.message() == null ? "" : request.message().trim();
        if (message.isEmpty()) {
            throw new IllegalArgumentException("Type a message first.");
        }
        if (message.length() > MAX_MESSAGE_LENGTH) {
            throw new IllegalArgumentException("Please keep messages under " + MAX_MESSAGE_LENGTH + " characters.");
        }
        limiter.checkMessage(owner.id(), clientIp(http));
        return assistant.handle(owner, message, zone(timezone));
    }

    /** Applies a change the assistant proposed (or an undo). No model call, so it skips the message limit. */
    @PostMapping("/apply")
    public Change.Applied apply(@RequestHeader(value = "Authorization", required = false) String auth,
                                @RequestHeader(value = "X-Timezone", required = false) String timezone,
                                @RequestBody Change change) {
        Owner owner = owners.resolve(auth);
        return changes.apply(owner, change, zone(timezone));
    }

    @PostMapping("/reminders")
    public Map<String, Boolean> reminders(@RequestHeader(value = "Authorization", required = false) String auth,
                                          @RequestParam boolean enabled) {
        Owner owner = owners.resolve(auth);
        assistant.store(owner).setReminders(owner, enabled);
        return Map.of("enabled", enabled);
    }

    static ZoneId zone(String timezone) {
        try {
            return timezone == null || timezone.isBlank() ? ZoneId.of("UTC") : ZoneId.of(timezone);
        } catch (RuntimeException e) {
            return ZoneId.of("UTC");
        }
    }

    /** Hosts like Render put the visitor's address first in X-Forwarded-For. */
    static String clientIp(HttpServletRequest http) {
        String forwarded = http.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return http.getRemoteAddr();
    }
}
