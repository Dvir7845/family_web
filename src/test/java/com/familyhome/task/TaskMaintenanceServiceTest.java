package com.familyhome.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.familyhome.member.AppUser;
import com.familyhome.member.AppUserRepository;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@ActiveProfiles("test")
class TaskMaintenanceServiceTest {

    @Autowired private TaskRepository taskRepository;
    @Autowired private AppUserRepository userRepository;

    @Test
    void deletesCompletedOrExpiredOneTimeTasksAndKeepsTodayAndFutureTasks() {
        // 2030-03-09 22:30 UTC is already 2030-03-10 00:30 in Asia/Jerusalem (UTC+2).
        Clock clock =
                Clock.fixed(Instant.parse("2030-03-09T22:30:00Z"), ZoneId.of("Asia/Jerusalem"));
        TaskMaintenanceService maintenanceService =
                new TaskMaintenanceService(taskRepository, clock);
        AppUser owner = userRepository.saveAndFlush(new AppUser("member", "unused"));
        LocalDate today = LocalDate.of(2030, 3, 10);

        OneTimeTask completedOneTime = new OneTimeTask("Done once", "", owner, today.plusDays(7));
        completedOneTime.markAsCompleted("member", Instant.parse("2030-03-09T12:00:00Z"));

        OneTimeTask expiredOneTime = new OneTimeTask("Overdue once", "", owner, today.minusDays(1));
        OneTimeTask dueToday = new OneTimeTask("Due today", "", owner, today);
        OneTimeTask futureOneTime = new OneTimeTask("Due later", "", owner, today.plusDays(1));

        RecurringTask completedRecurring =
                new RecurringTask("Done weekly", "", owner, DayOfWeek.SUNDAY);
        completedRecurring.markAsCompleted("member", Instant.parse("2030-03-09T12:00:00Z"));
        RecurringTask openRecurring = new RecurringTask("Open weekly", "", owner, DayOfWeek.MONDAY);

        taskRepository.saveAllAndFlush(
                List.of(
                        completedOneTime,
                        expiredOneTime,
                        dueToday,
                        futureOneTime,
                        completedRecurring,
                        openRecurring));

        maintenanceService.deleteAllCompletedOneTimeTasks();

        Set<Long> remainingIds =
                taskRepository.findAll().stream().map(BaseTask::getId).collect(Collectors.toSet());

        assertEquals(
                Set.of(
                        dueToday.getId(),
                        futureOneTime.getId(),
                        completedRecurring.getId(),
                        openRecurring.getId()),
                remainingIds);
    }

    @Test
    void resetsOnlyRecurringTaskCompletionStatus() {
        TaskMaintenanceService maintenanceService =
                new TaskMaintenanceService(taskRepository, Clock.systemUTC());
        AppUser owner = userRepository.saveAndFlush(new AppUser("member2", "unused"));

        RecurringTask completedRecurring = new RecurringTask("Weekly", "", owner, DayOfWeek.SUNDAY);
        completedRecurring.markAsCompleted("member2", Instant.parse("2026-11-15T12:00:00Z"));

        OneTimeTask completedOneTime =
                new OneTimeTask("Once", "", owner, LocalDate.of(2026, 11, 15));
        completedOneTime.markAsCompleted("member2", Instant.parse("2026-11-15T12:00:00Z"));

        taskRepository.saveAllAndFlush(List.of(completedRecurring, completedOneTime));

        maintenanceService.resetWeeklyTaskCompletionStatus();

        BaseTask reloadedRecurring =
                taskRepository.findById(completedRecurring.getId()).orElseThrow();
        assertFalse(reloadedRecurring.isCompleted());
        assertNull(reloadedRecurring.getCompletedAt());
        assertNull(reloadedRecurring.getCompletedByUsername());

        BaseTask reloadedOneTime = taskRepository.findById(completedOneTime.getId()).orElseThrow();
        assertTrue(reloadedOneTime.isCompleted());
        assertNotNull(reloadedOneTime.getCompletedAt());
        assertEquals("member2", reloadedOneTime.getCompletedByUsername());
    }

    @Test
    void schedulesOneTimeTaskCleanupWeeklyOnSundayMidnight() throws NoSuchMethodException {
        Method method =
                TaskMaintenanceService.class.getDeclaredMethod("deleteAllCompletedOneTimeTasks");
        Scheduled scheduled = method.getAnnotation(Scheduled.class);

        assertNotNull(scheduled);
        assertEquals("0 0 0 * * SUN", scheduled.cron());
        assertEquals("${app.time-zone:Asia/Jerusalem}", scheduled.zone());

        CronExpression cron = CronExpression.parse(scheduled.cron());
        assertEquals(
                LocalDateTime.of(2026, 11, 15, 0, 0),
                cron.next(LocalDateTime.of(2026, 11, 8, 0, 1)));
    }

    @Test
    void completedOneTimeTaskStaysCountedInWeeklyStatisticsUntilSundayReset() {
        ZoneId zone = ZoneId.of("Asia/Jerusalem");
        AppUser alice = userRepository.saveAndFlush(new AppUser("alice_weekly", "unused"));
        OneTimeTask task = new OneTimeTask("Midweek task", "", alice, LocalDate.of(2026, 11, 9));
        Instant completedAt = ZonedDateTime.of(2026, 11, 9, 10, 0, 0, 0, zone).toInstant();
        task.markAsCompleted("alice_weekly", completedAt);
        taskRepository.saveAndFlush(task);

        Clock wednesdayClock =
                Clock.fixed(ZonedDateTime.of(2026, 11, 11, 12, 0, 0, 0, zone).toInstant(), zone);
        TaskStatisticsService.WeeklyStatistics midWeekStats =
                new TaskStatisticsService(taskRepository, userRepository, wednesdayClock).weekly();
        assertEquals(LocalDate.of(2026, 11, 8), midWeekStats.weekStart());
        assertEquals(LocalDate.of(2026, 11, 14), midWeekStats.weekEnd());
        assertEquals(1L, completedCountFor(midWeekStats, "alice_weekly"));

        Clock saturdayClock =
                Clock.fixed(ZonedDateTime.of(2026, 11, 14, 23, 30, 0, 0, zone).toInstant(), zone);
        TaskStatisticsService.WeeklyStatistics endOfWeekStats =
                new TaskStatisticsService(taskRepository, userRepository, saturdayClock).weekly();
        assertEquals(1L, completedCountFor(endOfWeekStats, "alice_weekly"));

        Clock sundayClock =
                Clock.fixed(ZonedDateTime.of(2026, 11, 15, 0, 0, 0, 0, zone).toInstant(), zone);
        new TaskMaintenanceService(taskRepository, sundayClock).deleteAllCompletedOneTimeTasks();

        assertTrue(taskRepository.findById(task.getId()).isEmpty());
        TaskStatisticsService.WeeklyStatistics nextWeekStats =
                new TaskStatisticsService(taskRepository, userRepository, sundayClock).weekly();
        assertEquals(LocalDate.of(2026, 11, 15), nextWeekStats.weekStart());
        assertEquals(0L, completedCountFor(nextWeekStats, "alice_weekly"));
    }

    private long completedCountFor(TaskStatisticsService.WeeklyStatistics stats, String username) {
        return stats.members().stream()
                .filter(member -> member.username().equals(username))
                .findFirst()
                .orElseThrow()
                .completedCount();
    }
}
