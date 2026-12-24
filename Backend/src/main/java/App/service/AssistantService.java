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
 * (create, delete, reschedule, answer about the schedule, or plain chat). Every message costs exactly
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

    public String handle(Owner owner, String message, ZoneId zone) {
        String intent = parsingAssistant.chat(message).trim().toLowerCase(Locale.ROOT);
        log.info("intent={} owner={}", intent, owner.demo() ? "demo" : "google");
        if (intent.contains("reschedule")) {
            return reschedule(owner, message, zone);
        } else if (intent.contains("create")) {
            return create(owner, message, zone);
        } else if (intent.contains("delete")) {
            return delete(owner, message, zone);
        } else if (intent.contains("schedule")) {
            return answerAboutSchedule(owner, message, zone);
        }
        return chatBot.chat(owner.id(), message);
    }

    private String now(ZoneId zone) {
        ZonedDateTime now = ZonedDateTime.now(zone);
        return now.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, Locale.US) + ", "
                + now.toOffsetDateTime().withNano(0) + " (time zone " + zone + ")";
    }

    String create(Owner owner, String message, ZoneId zone) {
        String answer = creationAssistant.chat("The current time is " + now(zone) + ". " + message);
        List<AppEvent> created = new ArrayList<>();
        for (JsonElement element : parseEventArray(answer)) {
            JsonObject item = element.getAsJsonObject();
            String summary = text(item, "summary");
            Instant end = parseTime(text(item, "endTime"));
            Instant start = Optional.ofNullable(parseTime(text(item, "startTime"))).orElse(end);
            if (summary == null || start == null || end == null) {
                continue;
            }
            if (end.isBefore(start)) {
                end = start;
            }
            boolean dynamic = Boolean.parseBoolean(text(item, "isDynamic"));
            int priority = dynamic ? priorityOf(text(item, "priority")) : 10;
            created.add(store(owner).insert(owner,
                    new AppEvent(null, owner.id(), summary, start, end, dynamic, priority)));
        }
        if (created.isEmpty()) {
            return "I couldn't work out the event's date and time. Try something like "
                    + "\"Gym tomorrow at 6pm for an hour\".";
        }
        StringBuilder reply = new StringBuilder(created.size() == 1 ? "Added " : "Added these events: ");
        for (int i = 0; i < created.size(); i++) {
            AppEvent e = created.get(i);
            reply.append(i == 0 ? "" : "; ").append('"').append(e.getSummary()).append("\" on ")
                    .append(FRIENDLY.format(e.getStartTime().atZone(zone)));
        }
        reply.append('.');
        return reply.toString();
    }

    String delete(Owner owner, String message, ZoneId zone) {
        Optional<AppEvent> match = findEvent(owner, message, zone);
        if (match.isEmpty()) {
            return "I couldn't find that event in your upcoming schedule.";
        }
        store(owner).delete(owner, match.get().getEventId());
        return "Deleted \"" + match.get().getSummary() + "\".";
    }

    /** One model call picks the event and its new times; the id must be one of the owner's events. */
    String reschedule(Owner owner, String message, ZoneId zone) {
        List<AppEvent> events = upcoming(owner);
        if (events.isEmpty()) {
            return "I couldn't find that event in your upcoming schedule.";
        }
        String answer = rescheduleAssistant.chat("The current time is " + now(zone) + ".\n"
                + eventList(events, zone) + "\n" + message);
        JsonObject choice = parseObject(answer);
        String id = choice == null ? null : text(choice, "eventId");
        Optional<AppEvent> match = events.stream().filter(e -> e.getEventId().equals(id)).findFirst();
        if (match.isEmpty()) {
            return "I couldn't find that event in your upcoming schedule.";
        }
        AppEvent old = match.get();
        Instant start = parseTime(text(choice, "startTime"));
        Instant end = parseTime(text(choice, "endTime"));
        if (start == null) {
            return "I couldn't work out the new time. Try something like \"Move the gym to Friday at 7am\".";
        }
        if (end == null || end.isBefore(start)) {
            end = start.plus(Duration.between(old.getStartTime(), old.getEndTime()));
        }
        store(owner).insert(owner, new AppEvent(null, owner.id(), old.getSummary(), start, end,
                old.isDynamic(), old.getPriority()));
        store(owner).delete(owner, old.getEventId());
        return "Moved \"" + old.getSummary() + "\" to " + FRIENDLY.format(start.atZone(zone)) + ".";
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
