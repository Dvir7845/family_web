package com.familyhome.event;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends JpaRepository<Event, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "DELETE FROM event_invitees WHERE user_id = :userId", nativeQuery = true)
    void deleteInviteeByUserId(@Param("userId") Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value =
                    """
                    DELETE FROM event_invitees
                    WHERE event_id IN (
                        SELECT id FROM events
                        WHERE event_date < :cutoff
                    )
                    """,
            nativeQuery = true)
    int deleteInviteesByEventDateBefore(@Param("cutoff") LocalDate cutoff);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Event e WHERE e.eventDate < :cutoff")
    int deleteEventsByEventDateBefore(@Param("cutoff") LocalDate cutoff);

    @Override
    @EntityGraph(attributePaths = "invitedUsers")
    Optional<Event> findById(Long id);
}
