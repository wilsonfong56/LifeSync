package App.service;

import App.auth.Owner;
import App.calendar.CalendarStore;
import App.calendar.DbCalendarStore;
import App.calendar.GoogleCalendarStore;
import App.model.AppEvent;
import App.service.Assistants.CreationAssistant;
import App.service.Assistants.DeletionAssistant;
import App.service.Assistants.ParsingAssistant;
import App.service.Assistants.RescheduleAssistant;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Routes one chat message: a parsing assistant names the intent, then a specialist handles it
 * (create, delete, reschedule, answer about the schedule, or plain chat). Changes come back as a proposal
 * that the visitor applies through {@link ChangeService}; nothing is written here. Every message costs exactly
 * two model calls, which keeps a free-tier quota (Groq: 10 requests a minute) usable.
 * Every read and write goes through the owner's own CalendarStore.
 */
@Service
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
    private static final Duration LOOKAHEAD = Duration.ofDays(60);
    private static final DateTimeFormatter FRIENDLY =
            DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", Locale.US);

    private final ParsingAssistant parsingAssistant;
    private final CreationAssistant creationAssistant;
    private final DeletionAssistant deletionAssistant;
    private final RescheduleAssistant rescheduleAssistant;
    private final ChatBot chatBot;
    private final DbCalendarStore dbStore;
    private final GoogleCalendarStore googleStore;

    public AssistantService(ParsingAssistant parsingAssistant, CreationAssistant creationAssistant,
                            DeletionAssistant deletionAssistant, RescheduleAssistant rescheduleAssistant,
                            ChatBot chatBot, DbCalendarStore dbStore, GoogleCalendarStore googleStore) {
        this.parsingAssistant = parsingAssistant;
        this.creationAssistant = creationAssistant;
        this.deletionAssistant = deletionAssistant;
        this.rescheduleAssistant = rescheduleAssistant;
        this.chatBot = chatBot;
        this.dbStore = dbStore;
        this.googleStore = googleStore;
    }

    public CalendarStore store(Owner owner) {
        return owner.demo() ? dbStore : googleStore;
    }

    public Change.ChatResult handle(Owner owner, String message, ZoneId zone) {
        String intent = parsingAssistant.chat(message).trim().toLowerCase(Locale.ROOT);
        log.info("intent={} owner={}", intent, owner.demo() ? "demo" : "google");
        if (intent.contains("reschedule")) {
            return reschedule(owner, message, zone);
        } else if (intent.contains("create")) {
            return create(owner, message, zone);
        } else if (intent.contains("delete")) {
            return delete(owner, message, zone);
        } else if (intent.contains("schedule")) {
            return new Change.ChatResult(answerAboutSchedule(owner, message, zone), null);
        }
        return new Change.ChatResult(chatBot.chat(owner.id(), message), null);
    }

    private String now(ZoneId zone) {
        ZonedDateTime now = ZonedDateTime.now(zone);
        return now.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, Locale.US) + ", "
                + now.toOffsetDateTime().withNano(0) + " (time zone " + zone + ")";
    }

    /** Proposes the events in the message; nothing is saved until the visitor applies it. */
    Change.ChatResult create(Owner owner, String message, ZoneId zone) {
        String answer = creationAssistant.chat("The current time is " + now(zone) + ". " + message);
        List<Change.EventView> drafts = new ArrayList<>();
        for (JsonElement element : parseEventArray(answer)) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject item = element.getAsJsonObject();
            String summary = text(item, "summary");
            Instant end = parseTime(text(item, "endTime"));
            Instant start = Optional.ofNullable(parseTime(text(item, "startTime"))).orElse(end);
            if (summary == null || summary.isBlank() || start == null || end == null) {
                continue;
            }
            if (end.isBefore(start)) {
                end = start;
            }
            boolean dynamic = Boolean.parseBoolean(text(item, "isDynamic"));
            int priority = dynamic ? priorityOf(text(item, "priority")) : 10;
            drafts.add(new Change.EventView(null, summary.trim(), start, end, dynamic, priority));
        }
        if (drafts.isEmpty()) {
            return new Change.ChatResult("I couldn't work out the event's date and time. Try something like "
                    + "\"Gym tomorrow at 6pm for an hour\".", null);
        }
        StringBuilder reply = new StringBuilder(drafts.size() == 1 ? "Add " : "Add these events: ");
        for (int i = 0; i < drafts.size(); i++) {
            Change.EventView e = drafts.get(i);
            reply.append(i == 0 ? "" : "; ").append('"').append(e.summary()).append("\" on ")
                    .append(FRIENDLY.format(e.startTime().atZone(zone)));
        }
        reply.append('?');
        return new Change.ChatResult(reply.toString(), new Change("create", drafts, null));
    }

    Change.ChatResult delete(Owner owner, String message, ZoneId zone) {
        Optional<AppEvent> match = findEvent(owner, message, zone);
        if (match.isEmpty()) {
            return new Change.ChatResult("I couldn't find that event in your upcoming schedule.", null);
        }
        AppEvent e = match.get();
        return new Change.ChatResult("Delete \"" + e.getSummary() + "\" on " + FRIENDLY.format(e.getStartTime().atZone(zone)) + "?",
                new Change("delete", List.of(ChangeService.view(e)), null));
    }

    /** One model call picks the event and its new times; the id must be one of the owner's events. */
    Change.ChatResult reschedule(Owner owner, String message, ZoneId zone) {
        List<AppEvent> events = upcoming(owner);
        if (events.isEmpty()) {
            return new Change.ChatResult("I couldn't find that event in your upcoming schedule.", null);
        }
        String answer = rescheduleAssistant.chat("The current time is " + now(zone) + ".\n"
                + eventList(events, zone) + "\n" + message);
        JsonObject choice = parseObject(answer);
        String id = choice == null ? null : text(choice, "eventId");
        Optional<AppEvent> match = events.stream().filter(e -> e.getEventId().equals(id)).findFirst();
        if (match.isEmpty()) {
            return new Change.ChatResult("I couldn't find that event in your upcoming schedule.", null);
        }
        AppEvent old = match.get();
        Instant start = parseTime(text(choice, "startTime"));
        Instant end = parseTime(text(choice, "endTime"));
        if (start == null) {
            return new Change.ChatResult("I couldn't work out the new time. Try something like \"Move the gym to Friday at 7am\".", null);
        }
        if (end == null || end.isBefore(start)) {
            end = start.plus(Duration.between(old.getStartTime(), old.getEndTime()));
        }
        Change.EventView previous = ChangeService.view(old);
        Change.EventView next = new Change.EventView(old.getEventId(), old.getSummary(), start, end,
                old.isDynamic(), old.getPriority());
        return new Change.ChatResult("Move \"" + old.getSummary() + "\" to " + FRIENDLY.format(start.atZone(zone)) + "?",
                new Change("move", List.of(next), previous));
    }

    String answerAboutSchedule(Owner owner, String message, ZoneId zone) {
        Instant now = Instant.now();
        List<AppEvent> events = store(owner).list(owner, now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(14)));
        StringBuilder schedule = new StringBuilder();
        for (AppEvent e : events) {
            schedule.append("- ").append(e.getSummary()).append(": ")
                    .append(FRIENDLY.format(e.getStartTime().atZone(zone))).append(" to ")
                    .append(FRIENDLY.format(e.getEndTime().atZone(zone))).append('\n');
        }
        return chatBot.chat(owner.id(), "Right now it is " + now(zone) + ". My schedule for the next two weeks:\n"
                + (schedule.length() == 0 ? "(empty)\n" : schedule)
                + "Question: " + message + "\nAnswer briefly, like a person would, without explaining your reasoning.");
    }

    private List<AppEvent> upcoming(Owner owner) {
        Instant now = Instant.now();
        return store(owner).list(owner, now.minus(Duration.ofDays(1)), now.plus(LOOKAHEAD));
    }

    private static String eventList(List<AppEvent> events, ZoneId zone) {
        JsonArray list = new JsonArray();
        for (AppEvent e : events) {
            JsonObject item = new JsonObject();
            item.addProperty("eventId", e.getEventId());
            item.addProperty("summary", e.getSummary());
            item.addProperty("startTime", e.getStartTime().atZone(zone).toOffsetDateTime().toString());
            item.addProperty("endTime", e.getEndTime().atZone(zone).toOffsetDateTime().toString());
            list.add(item);
        }
        return list.toString();
    }

    /** Asks the model which event the message means, then only accepts an id that is really the owner's. */
    private Optional<AppEvent> findEvent(Owner owner, String message, ZoneId zone) {
        List<AppEvent> events = upcoming(owner);
        if (events.isEmpty()) {
            return Optional.empty();
        }
        String answer = deletionAssistant.chat(eventList(events, zone) + "\n" + message).trim().replace("\"", "");
        return events.stream().filter(e -> answer.contains(e.getEventId())).findFirst();
    }

    private static int priorityOf(String text) {
        try {
            return Math.max(0, Math.min(10, Integer.parseInt(text.trim())));
        } catch (RuntimeException e) {
            return 5;
        }
    }

    static JsonObject parseObject(String answer) {
        int open = answer.indexOf('{');
        int close = answer.lastIndexOf('}');
        if (open < 0 || close <= open) {
            return null;
        }
        try {
            return JsonParser.parseString(answer.substring(open, close + 1)).getAsJsonObject();
        } catch (RuntimeException e) {
            return null;
        }
    }

    static JsonArray parseEventArray(String answer) {
        int open = answer.indexOf('[');
        int close = answer.lastIndexOf(']');
        if (open < 0 || close <= open) {
            return new JsonArray();
        }
        try {
            return JsonParser.parseString(answer.substring(open, close + 1)).getAsJsonArray();
        } catch (RuntimeException e) {
            return new JsonArray();
        }
    }

    static Instant parseTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(text.trim()).toInstant();
        } catch (RuntimeException e) {
            try {
                return Instant.parse(text.trim());
            } catch (RuntimeException ignored) {
                return null;
            }
        }
    }

    private static String text(JsonObject item, String key) {
        JsonElement value = item.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }
}
