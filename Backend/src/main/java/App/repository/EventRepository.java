package App.repository;

import App.model.AppEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<AppEvent, String> {

    List<AppEvent> findByOwnerIdAndEndTimeAfterAndStartTimeBeforeOrderByStartTime(
            String ownerId, Instant from, Instant to);

    Optional<AppEvent> findByOwnerIdAndEventId(String ownerId, String eventId);

    long countByOwnerId(String ownerId);

    @Transactional
    void deleteByOwnerIdAndEventId(String ownerId, String eventId);

    @Modifying
    @Transactional
    @Query("delete from AppEvent e where e.ownerId like 'demo:%' and e.createdAt < :cutoff")
    int deleteDemoEventsCreatedBefore(Instant cutoff);
}
