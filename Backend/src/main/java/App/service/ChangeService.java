package App.service;

import App.auth.Owner;
import App.calendar.CalendarStore;
import App.model.AppEvent;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Applies a proposed change to the visitor's own calendar and returns the change that undoes it. */
@Service
public class ChangeService {

    static final int MAX_EVENTS_PER_CHANGE = 10;
    static final int MAX_TITLE_LENGTH = 200;
    private static final DateTimeFormatter FRIENDLY = DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", Locale.US);

    private final AssistantService assistant;

    public ChangeService(AssistantService assistant) {
        this.assistant = assistant;
    }

    public Change.Applied apply(Owner owner, Change change, ZoneId zone) {
        if (change == null || change.kind() == null || change.events() == null || change.events().isEmpty()) {
            throw new IllegalArgumentException("There is no change to apply.");
        }
        if (change.events().size() > MAX_EVENTS_PER_CHANGE) {
            throw new IllegalArgumentException("A change can touch at most " + MAX_EVENTS_PER_CHANGE + " events.");
        }
        CalendarStore store = assistant.store(owner);
        return switch (change.kind()) {
            case "create" -> create(owner, store, change.events(), zone);
            case "delete" -> delete(owner, store, change.events());
            case "move" -> move(owner, store, change.events().get(0), zone);
            default -> throw new IllegalArgumentException("Unknown change.");
        };
    }

    private Change.Applied create(Owner owner, CalendarStore store, List<Change.EventView> drafts, ZoneId zone) {
        for (Change.EventView d : drafts) {
            checkTimes(d.summary(), d.startTime(), d.endTime());
        }
        List<Change.EventView> created = new ArrayList<>();
        for (Change.EventView d : drafts) {
            AppEvent saved = store.insert(owner, new AppEvent(null, owner.id(), d.summary().trim(),
                    d.startTime(), d.endTime(), d.dynamic(), Math.max(0, Math.min(10, d.priority()))));
            created.add(view(saved));
        }
        String reply = created.size() == 1
                ? "Added \"" + created.get(0).summary() + "\" on " + when(created.get(0).startTime(), zone) + "."
                : "Added " + created.size() + " events.";
        return new Change.Applied(reply, new Change("delete", created, null));
    }

    private Change.Applied delete(Owner owner, CalendarStore store, List<Change.EventView> targets) {
        List<Change.EventView> removed = new ArrayList<>();
        for (Change.EventView t : targets) {
            AppEvent stored = owned(owner, store, t.eventId());
            store.delete(owner, stored.getEventId());
            Change.EventView original = view(stored);
            removed.add(new Change.EventView(null, original.summary(), original.startTime(), original.endTime(),
                    original.dynamic(), original.priority()));
        }
        String reply = removed.size() == 1
                ? "Deleted \"" + removed.get(0).summary() + "\"."
                : "Deleted " + removed.size() + " events.";
        return new Change.Applied(reply, new Change("create", removed, null));
    }

    private Change.Applied move(Owner owner, CalendarStore store, Change.EventView target, ZoneId zone) {
        AppEvent stored = owned(owner, store, target.eventId());
        checkTimes(stored.getSummary(), target.startTime(), target.endTime());
        AppEvent moved = store.insert(owner, new AppEvent(null, owner.id(), stored.getSummary(),
                target.startTime(), target.endTime(), stored.isDynamic(), stored.getPriority()));
        store.delete(owner, stored.getEventId());
        Change.EventView now = view(moved);
        Change.EventView back = new Change.EventView(now.eventId(), now.summary(), stored.getStartTime(),
                stored.getEndTime(), now.dynamic(), now.priority());
        return new Change.Applied("Moved \"" + now.summary() + "\" to " + when(now.startTime(), zone) + ".",
                new Change("move", List.of(back), now));
    }

    /** Only an event that is really in this visitor's calendar can be deleted or moved. */
    private static AppEvent owned(Owner owner, CalendarStore store, String eventId) {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("That event is no longer in your calendar.");
        }
        Instant now = Instant.now();
        return store.list(owner, now.minus(Duration.ofDays(400)), now.plus(Duration.ofDays(400))).stream()
                .filter(e -> eventId.equals(e.getEventId()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("That event is no longer in your calendar."));
    }

    private static void checkTimes(String summary, Instant start, Instant end) {
        if (summary == null || summary.isBlank() || summary.length() > MAX_TITLE_LENGTH) {
            throw new IllegalArgumentException("Each event needs a title under " + MAX_TITLE_LENGTH + " characters.");
        }
        if (start == null || end == null || end.isBefore(start) || Duration.between(start, end).toDays() > 14) {
            throw new IllegalArgumentException("Each event needs a start and an end, at most 14 days apart.");
        }
    }

    static Change.EventView view(AppEvent e) {
        return new Change.EventView(e.getEventId(), e.getSummary(), e.getStartTime(), e.getEndTime(),
                e.isDynamic(), e.getPriority());
    }

    private static String when(Instant t, ZoneId zone) {
        return FRIENDLY.format(t.atZone(zone));
    }
}
