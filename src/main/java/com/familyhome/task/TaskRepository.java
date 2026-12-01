package com.familyhome.task;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TaskRepository extends JpaRepository<BaseTask, Long> {

    List<BaseTask> findByCompletedAtGreaterThanEqualAndCompletedAtLessThan(
            Instant start, Instant end);

    Optional<BaseTask> findByIdAndOwnerId(Long id, Long ownerId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            "DELETE FROM OneTimeTask t WHERE t.completed = true OR (t.taskDate IS NOT NULL AND t.taskDate < :today)")
    int deleteCompletedOrExpiredOneTimeTasks(@Param("today") LocalDate today);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            "UPDATE RecurringTask t SET t.completed = false, t.completedAt = null, t.completedByUsername = null")
    int resetAllRecurringTasks();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE BaseTask t SET t.owner = null WHERE t.owner.id = :ownerId")
    int clearOwnerByUserId(@Param("ownerId") Long ownerId);

    @Query(
            """
            SELECT t.completedByUsername AS username , COUNT(t) AS count
                  FROM BaseTask t
                  WHERE t.completed = true
                  AND t.completedByUsername IS NOT NULL
                  AND t.completedAt >= :start
                  AND t.completedAt < :end
                  GROUP BY t.completedByUsername
            """)
    List<CompletedTaskCount> countCompletedByUsernameBetween(
            @Param("start") Instant start, @Param("end") Instant end);

    @Override
    @EntityGraph(attributePaths = "owner")
    Page<BaseTask> findAll(Pageable pageable);

    interface CompletedTaskCount {
        String getUsername();

        long getCount();
    }
}
