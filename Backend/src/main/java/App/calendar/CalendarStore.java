package App.calendar;

import App.auth.Owner;
import App.model.AppEvent;

import java.time.Instant;
import java.util.List;

/** Where an owner's events live: the app database (demo) or Google Calendar. */
public interface CalendarStore {

    List<AppEvent> list(Owner owner, Instant from, Instant to);

    /** Saves a new event and returns it with its final id. */
    AppEvent insert(Owner owner, AppEvent event);

    void delete(Owner owner, String eventId);

    /** Turns email/popup reminders on or off for upcoming events. */
    void setReminders(Owner owner, boolean enabled);
}
