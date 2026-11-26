package App.service;

import App.auth.Owner;
import App.model.AppEvent;
import App.repository.EventRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

/** Gives each new demo calendar a believable week, and clears demo data after 7 days. */
@Component
public class DemoSeeder {

    static final Duration DEMO_LIFETIME = Duration.ofDays(7);

    private final EventRepository repository;

    public DemoSeeder(EventRepository repository) {
        this.repository = repository;
    }

    public void seed(Owner owner, ZoneId zone) {
        LocalDate today = LocalDate.now(zone);
        add(owner, zone, today, "09:30", 45, "Team standup", false, 10);
        add(owner, zone, today.plusDays(1), "18:00", 60, "Gym", true, 3);
        add(owner, zone, today.plusDays(1), "14:00", 60, "Dentist appointment", false, 10);
        add(owner, zone, today.plusDays(2), "19:00", 120, "Study for algorithms exam", true, 7);
        add(owner, zone, today.plusDays(3), "12:00", 60, "Lunch with Sam", true, 1);
        add(owner, zone, today.plusDays(4), "16:00", 60, "Project report due", false, 10);
        add(owner, zone, today.plusDays(5), "10:00", 90, "Farmers market", true, 0);
        add(owner, zone, today.plusDays(6), "15:00", 60, "Call with Mom", true, 2);
    }

    private void add(Owner owner, ZoneId zone, LocalDate date, String time, int minutes,
                     String summary, boolean dynamic, int priority) {
        Instant start = date.atTime(LocalTime.parse(time)).atZone(zone).toInstant();
        repository.save(new AppEvent(UUID.randomUUID().toString(), owner.id(), summary,
                start, start.plus(Duration.ofMinutes(minutes)), dynamic, priority));
    }

    @Scheduled(cron = "0 17 3 * * *")
    public void deleteOldDemoData() {
        repository.deleteDemoEventsCreatedBefore(Instant.now().minus(DEMO_LIFETIME));
    }
}
