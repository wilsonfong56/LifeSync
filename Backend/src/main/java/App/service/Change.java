package App.service;

import java.time.Instant;
import java.util.List;

/**
 * A calendar change the assistant proposes, which the visitor applies with one click.
 * The browser sends it back to apply it; the server re-checks every id against the visitor's own events.
 *
 * <ul>
 *   <li>{@code create}: {@code events} are the new events (no ids yet).</li>
 *   <li>{@code delete}: {@code events} are the events to remove (ids set).</li>
 *   <li>{@code move}: {@code events} holds one event at its new time; {@code previous} is where it is now.</li>
 * </ul>
 */
public record Change(String kind, List<EventView> events, EventView previous) {

    public record EventView(String eventId, String summary, Instant startTime, Instant endTime,
                            boolean dynamic, int priority) {}

    /** What applying a change did, and the change that reverses it. */
    public record Applied(String reply, Change undo) {}

    /** A chat answer: always a reply, and a proposal when the message asked for a change. */
    public record ChatResult(String reply, Change proposal) {}
}
