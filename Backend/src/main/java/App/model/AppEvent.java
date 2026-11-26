package App.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One calendar event. For demo visitors this row IS the event; for Google users it is
 * a copy of the Google event that also keeps LifeSync's own fields (priority, dynamic).
 * Every row belongs to exactly one owner, and every query filters on it.
 */
@Entity
@Table(name = "events", indexes = @Index(columnList = "ownerId,startTime"))
public class AppEvent {

    @Id
    private String eventId;

    @Column(nullable = false)
    private String ownerId;

    private String summary;
    private Instant startTime;
    private Instant endTime;
    private int priority;
    private boolean dynamic;
    private Instant createdAt;

    public AppEvent() {}

    public AppEvent(String eventId, String ownerId, String summary, Instant startTime, Instant endTime,
                    boolean dynamic, int priority) {
        this.eventId = eventId;
        this.ownerId = ownerId;
        this.summary = summary;
        this.startTime = startTime;
        this.endTime = endTime;
        this.dynamic = dynamic;
        this.priority = priority;
        this.createdAt = Instant.now();
    }

    public String getEventId() { return eventId; }
    public String getOwnerId() { return ownerId; }
    public String getSummary() { return summary; }
    public Instant getStartTime() { return startTime; }
    public Instant getEndTime() { return endTime; }
    public int getPriority() { return priority; }
    public boolean isDynamic() { return dynamic; }
    public Instant getCreatedAt() { return createdAt; }

    public void setEventId(String eventId) { this.eventId = eventId; }
    public void setPriority(int priority) { this.priority = priority; }
    public void setDynamic(boolean dynamic) { this.dynamic = dynamic; }
}
