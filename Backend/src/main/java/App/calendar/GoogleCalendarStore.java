package App.calendar;

import App.auth.Owner;
import App.model.AppEvent;
import App.repository.EventRepository;
import com.google.api.client.auth.oauth2.BearerToken;
import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.util.DateTime;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.model.Event;
import com.google.api.services.calendar.model.EventDateTime;
import com.google.api.services.calendar.model.EventReminder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * Google users: Google Calendar is the source of truth. The app database keeps a copy of
 * the events LifeSync created, for the priority and dynamic fields Google has no place for.
 * A Calendar client is built per request from that user's own token, never shared.
 */
@Component
public class GoogleCalendarStore implements CalendarStore {

    private final EventRepository repository;

    public GoogleCalendarStore(EventRepository repository) {
        this.repository = repository;
    }

    private Calendar client(Owner owner) {
        try {
            Credential credential = new Credential(BearerToken.authorizationHeaderAccessMethod())
                    .setAccessToken(owner.googleAccessToken());
            return new Calendar.Builder(GoogleNetHttpTransport.newTrustedTransport(),
                    GsonFactory.getDefaultInstance(), credential)
                    .setApplicationName("LifeSync")
                    .build();
        } catch (Exception e) {
            throw new IllegalStateException("Could not reach Google Calendar", e);
        }
    }

    @Override
    public List<AppEvent> list(Owner owner, Instant from, Instant to) {
        try {
            List<Event> items = client(owner).events().list("primary")
                    .setTimeMin(new DateTime(from.toEpochMilli()))
                    .setTimeMax(new DateTime(to.toEpochMilli()))
                    .setSingleEvents(true)
                    .setOrderBy("startTime")
                    .setMaxResults(250)
                    .execute().getItems();
            List<AppEvent> events = new ArrayList<>();
            for (Event item : items) {
                Instant start = toInstant(item.getStart());
                Instant end = toInstant(item.getEnd());
                if (start == null || end == null) {
                    continue;
                }
                AppEvent event = new AppEvent(item.getId(), owner.id(),
                        item.getSummary() == null ? "(no title)" : item.getSummary(), start, end, false, 10);
                repository.findByOwnerIdAndEventId(owner.id(), item.getId()).ifPresent(saved -> {
                    event.setPriority(saved.getPriority());
                    event.setDynamic(saved.isDynamic());
                });
                events.add(event);
            }
            return events;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Instant toInstant(EventDateTime time) {
        if (time == null) {
            return null;
        }
        if (time.getDateTime() != null) {
            return Instant.ofEpochMilli(time.getDateTime().getValue());
        }
        if (time.getDate() != null) { // all-day event
            return LocalDate.parse(time.getDate().toStringRfc3339()).atStartOfDay(ZoneOffset.UTC).toInstant();
        }
        return null;
    }

    @Override
    public AppEvent insert(Owner owner, AppEvent event) {
        try {
            Event created = client(owner).events().insert("primary", new Event()
                    .setSummary(event.getSummary())
                    .setStart(new EventDateTime().setDateTime(new DateTime(event.getStartTime().toEpochMilli())))
                    .setEnd(new EventDateTime().setDateTime(new DateTime(event.getEndTime().toEpochMilli()))))
                    .execute();
            event.setEventId(created.getId());
            return repository.save(event);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void delete(Owner owner, String eventId) {
        try {
            client(owner).events().delete("primary", eventId).execute();
            repository.deleteByOwnerIdAndEventId(owner.id(), eventId);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void setReminders(Owner owner, boolean enabled) {
        Calendar calendar = client(owner);
        try {
            List<Event> items = calendar.events().list("primary")
                    .setTimeMin(new DateTime(System.currentTimeMillis()))
                    .setSingleEvents(true)
                    .setMaxResults(50)
                    .execute().getItems();
            for (Event item : items) {
                List<EventReminder> overrides = enabled
                        ? List.of(new EventReminder().setMethod("email").setMinutes(30),
                                  new EventReminder().setMethod("popup").setMinutes(30))
                        : List.of();
                item.setReminders(new Event.Reminders().setUseDefault(false).setOverrides(overrides));
                calendar.events().update("primary", item.getId(), item).execute();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
