package App.calendar;

import App.auth.Owner;
import App.model.AppEvent;
import App.repository.EventRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Demo calendars: events live only in the app database, scoped to the owner. */
@Component
public class DbCalendarStore implements CalendarStore {

    static final int MAX_EVENTS_PER_OWNER = 200;

    private final EventRepository repository;

    public DbCalendarStore(EventRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<AppEvent> list(Owner owner, Instant from, Instant to) {
        return repository.findByOwnerIdAndEndTimeAfterAndStartTimeBeforeOrderByStartTime(owner.id(), from, to);
    }

    @Override
    public AppEvent insert(Owner owner, AppEvent event) {
        if (repository.countByOwnerId(owner.id()) >= MAX_EVENTS_PER_OWNER) {
            throw new IllegalArgumentException("This demo calendar is full (" + MAX_EVENTS_PER_OWNER
                    + " events). Delete some events or start a new demo.");
        }
        event.setEventId(UUID.randomUUID().toString());
        return repository.save(event);
    }

    @Override
    public void delete(Owner owner, String eventId) {
        repository.deleteByOwnerIdAndEventId(owner.id(), eventId);
    }

    @Override
    public void setReminders(Owner owner, boolean enabled) {
        throw new IllegalArgumentException("Reminders are only available with Google Calendar.");
    }
}
