package com.familyhome.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.familyhome.exception.BusinessRuleException;
import com.familyhome.exception.ForbiddenOperationException;
import com.familyhome.exception.ResourceNotFoundException;
import com.familyhome.member.AppUser;
import com.familyhome.member.AppUserRepository;
import com.familyhome.security.AuthService;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

class TaskServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-15T10:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneId.of("Asia/Jerusalem"));
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final AppUserRepository users = mock(AppUserRepository.class);
    private final TaskService service =
            new TaskService(tasks, users, FIXED_CLOCK, new AuthService(users));
    private final AppUser member1 = new AppUser("member1", "unused");
    private final AppUser member2 = new AppUser("member2", "unused");

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(member1, "id", 1L);
        ReflectionTestUtils.setField(member2, "id", 2L);
        when(users.findById(1L)).thenReturn(Optional.of(member1));
        when(users.findById(2L)).thenReturn(Optional.of(member2));
        when(users.findByUsername("member1")).thenReturn(Optional.of(member1));
        when(users.findByUsername("member2")).thenReturn(Optional.of(member2));
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void completesTaskOwnedByCurrentUser() {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken("member1", null, List.of()));

        OneTimeTask task =
                new OneTimeTask("Shopping", "Buy milk", member1, LocalDate.of(2026, 11, 8));

        when(tasks.findById(10L)).thenReturn(Optional.of(task));

        assertFalse(task.isCompleted());

        TaskResponse result = service.completeTask(10L);

        assertTrue(result.completed());
        assertEquals("member1", result.completedByUsername());
        assertEquals(NOW, result.completedAt());
    }

    @Test
    void completeTaskThrowsNotFoundWhenTaskDoesNotExist() {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken("member1", null, List.of()));

        when(tasks.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.completeTask(99L));
    }

    @Test
    void completeTaskThrowsForbiddenWhenAssignedToAnotherMember() {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken("member1", null, List.of()));

        OneTimeTask otherTask =
                new OneTimeTask("Shopping", "Buy milk", member2, LocalDate.of(2026, 11, 8));
        when(tasks.findById(10L)).thenReturn(Optional.of(otherTask));

        assertThrows(ForbiddenOperationException.class, () -> service.completeTask(10L));
        assertFalse(otherTask.isCompleted());
    }

    @Test
    void createsOneTimeTaskWithScheduleAndOwner() {
        when(tasks.save(any(BaseTask.class))).thenAnswer(invocation -> invocation.getArgument(0));

        LocalDate date = LocalDate.of(2026, 11, 8);
        TaskRequest request =
                new TaskRequest("shopping", "buy milk", 1L, TaskType.ONETIME, date, null);
        List<TaskResponse> results = service.createTask(request);
        assertEquals(1, results.size());
        TaskResponse result = results.get(0);
        assertEquals("shopping", result.name());
        assertEquals("buy milk", result.description());
        assertEquals(TaskType.ONETIME, result.type());
        assertEquals(date, result.taskDate());
        assertEquals("member1", result.assigneeUsername());
        assertFalse(result.completed());
        verify(tasks).save(any(OneTimeTask.class));
    }

    @Test
    void updatesOneTimeTaskDetailsDateAndAssignee() {
        OneTimeTask existing =
                new OneTimeTask("Old Name", "Old Desc", member1, LocalDate.of(2026, 11, 8));
        when(tasks.findById(10L)).thenReturn(Optional.of(existing));

        LocalDate newDate = LocalDate.of(2026, 11, 15);
        TaskRequest request =
                new TaskRequest("New Name", "New Desc", 2L, TaskType.ONETIME, newDate, null);
        TaskResponse response = service.updateTask(10L, request);

        assertEquals(TaskType.ONETIME, response.type());
        assertEquals("New Name", response.name());
        assertEquals("New Desc", response.description());
        assertEquals(newDate, response.taskDate());
        assertEquals("member2", response.assigneeUsername());
    }

    @Test
    void updatesWeeklyTaskDetailsDayAndAssignee() {
        RecurringTask existing =
                new RecurringTask("Old Name", "Old Desc", member1, DayOfWeek.MONDAY);
        when(tasks.findById(10L)).thenReturn(Optional.of(existing));

        DayOfWeek newDay = DayOfWeek.TUESDAY;
        TaskRequest request =
                new TaskRequest("New Name", "New Desc", 2L, TaskType.WEEKLY, null, List.of(newDay));
        TaskResponse response = service.updateTask(10L, request);

        assertEquals(TaskType.WEEKLY, response.type());
        assertEquals("New Name", response.name());
        assertEquals("New Desc", response.description());
        assertEquals(newDay, response.day());
        assertEquals("member2", response.assigneeUsername());
    }

    @Test
    void updateTaskRejectsMismatchedTaskTypeWithBadRequest() {

        OneTimeTask existing =
                new OneTimeTask("Shopping", "Buy milk", member1, LocalDate.of(2026, 11, 8));
        when(tasks.findById(12L)).thenReturn(Optional.of(existing));

        TaskRequest weeklyRequest =
                new TaskRequest(
                        "Shopping",
                        "Buy chocolate",
                        2L,
                        TaskType.WEEKLY,
                        null,
                        List.of(DayOfWeek.SUNDAY));

        assertThrows(BusinessRuleException.class, () -> service.updateTask(12L, weeklyRequest));
        assertEquals(LocalDate.of(2026, 11, 8), existing.getTaskDate());
        assertEquals("Buy milk", existing.getDescription());
    }

    @Test
    void updateTaskRejectsChangingRecurringTaskToOneTime() {
        RecurringTask existing =
                new RecurringTask("Shopping", "Buy milk", member1, DayOfWeek.SUNDAY);
        when(tasks.findById(12L)).thenReturn(Optional.of(existing));

        TaskRequest oneTimeRequest =
                new TaskRequest(
                        "Shopping",
                        "Buy chocolate",
                        2L,
                        TaskType.ONETIME,
                        LocalDate.of(2026, 11, 8),
                        null);

        assertThrows(BusinessRuleException.class, () -> service.updateTask(12L, oneTimeRequest));
        assertEquals(DayOfWeek.SUNDAY, existing.getDay());
    }

    @Test
    void rejectsNonExistentAssignee() {
        when(users.findById(999L)).thenReturn(Optional.empty());

        TaskRequest request =
                new TaskRequest(
                        "Test", "Desc", 999L, TaskType.ONETIME, LocalDate.of(2026, 11, 8), null);

        assertThrows(BusinessRuleException.class, () -> service.createTask(request));
        verifyNoInteractions(tasks);
    }

    @Test
    void createsWeeklyTaskWithMultipleDays() {
        when(tasks.saveAll(anyIterable())).thenAnswer(invocation -> invocation.getArgument(0));
        List<TaskResponse> weeklyList =
                service.createTask(
                        new TaskRequest(
                                "Cleaning",
                                "Kitchen",
                                1L,
                                TaskType.WEEKLY,
                                null,
                                List.of(DayOfWeek.SUNDAY, DayOfWeek.TUESDAY, DayOfWeek.SUNDAY)));

        // list should contain 2 tasks (SUNDAY and TUESDAY, duplicates removed)
        assertEquals(2, weeklyList.size());
        assertEquals(TaskType.WEEKLY, weeklyList.get(0).type());
        assertEquals(DayOfWeek.SUNDAY, weeklyList.get(0).day());
        assertEquals(DayOfWeek.TUESDAY, weeklyList.get(1).day());
        assertEquals("member1", weeklyList.get(0).assigneeUsername());
        assertFalse(weeklyList.get(0).completed());
    }

    @Test
    void rejectsUpdateWeeklyTaskWithMultipleDays() {
        TaskRequest updateRequest =
                new TaskRequest(
                        "Test",
                        "Desc",
                        1L,
                        TaskType.WEEKLY,
                        null,
                        List.of(DayOfWeek.MONDAY, DayOfWeek.FRIDAY));
        assertThrows(BusinessRuleException.class, () -> service.updateTask(1L, updateRequest));
        verifyNoInteractions(tasks);
    }

    @Test
    void rejectsMissingAndConflictingScheduleFieldsBeforeSaving() {
        TaskRequest oneTimeReqWithoutDate =
                new TaskRequest("Test", "Desc", 1L, TaskType.ONETIME, null, null);
        TaskRequest weeklyReqWithoutDays =
                new TaskRequest("Test", "Desc", 1L, TaskType.WEEKLY, null, null);
        TaskRequest weeklyReqWithEmptyDays =
                new TaskRequest("Test", "Desc", 1L, TaskType.WEEKLY, null, List.of());
        TaskRequest oneTimeReqWithDate =
                new TaskRequest(
                        "test",
                        "desc",
                        1L,
                        TaskType.ONETIME,
                        LocalDate.of(2026, 11, 8),
                        List.of(DayOfWeek.SUNDAY));
        TaskRequest weeklyReqWithDate =
                new TaskRequest(
                        "test",
                        "desc",
                        1L,
                        TaskType.WEEKLY,
                        LocalDate.of(2026, 11, 8),
                        List.of(DayOfWeek.SUNDAY));
        assertThrows(BusinessRuleException.class, () -> service.createTask(oneTimeReqWithoutDate));
        assertThrows(BusinessRuleException.class, () -> service.createTask(weeklyReqWithoutDays));
        assertThrows(BusinessRuleException.class, () -> service.createTask(weeklyReqWithEmptyDays));
        assertThrows(BusinessRuleException.class, () -> service.createTask(oneTimeReqWithDate));
        assertThrows(BusinessRuleException.class, () -> service.createTask(weeklyReqWithDate));
        verifyNoInteractions(tasks);
    }

    @Test
    void getTaskByIdThrowsNotFoundWhenMissing() {
        when(tasks.findById(99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getTaskById(99L));
        verify(tasks).findById(99L);
    }

    @Test
    void deletesExistingTask() {
        OneTimeTask existing = new OneTimeTask("Test", "Desc", member1, LocalDate.of(2026, 11, 8));
        when(tasks.findById(10L)).thenReturn(Optional.of(existing));
        service.deleteTask(10L);
        verify(tasks).delete(existing);
    }

    @Test
    void deleteTaskThrowsNotFoundWhenMissing() {
        when(tasks.findById(99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.deleteTask(99L));
        verify(tasks, never()).delete(any());
    }
}
