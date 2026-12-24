package com.familyhome;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.familyhome.event.Event;
import com.familyhome.event.EventRepository;
import com.familyhome.member.AppUser;
import com.familyhome.member.AppUserRepository;
import com.familyhome.task.BaseTask;
import com.familyhome.task.OneTimeTask;
import com.familyhome.task.TaskRepository;
import com.familyhome.vehicle.Vehicle;
import com.familyhome.vehicle.VehicleBooking;
import com.familyhome.vehicle.VehicleBookingRepository;
import com.familyhome.vehicle.VehicleRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@ActiveProfiles("test")
class QueryCountRegressionTest {

    @Autowired private EntityManager entityManager;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private AppUserRepository userRepository;
    @Autowired private EventRepository eventRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private VehicleBookingRepository bookingRepository;

    @Test
    void paginatedEventsUseBatchFetchingInsteadOfNPlusOne() {
        AppUser u1 = userRepository.saveAndFlush(new AppUser("ev_u1", "hash"));
        AppUser u2 = userRepository.saveAndFlush(new AppUser("ev_u2", "hash"));
        LocalDate baseDate = LocalDate.of(2027, 2, 1);

        for (int i = 0; i < 5; i++) {
            eventRepository.save(new Event("Event " + i, baseDate.plusDays(i), Set.of(u1, u2)));
        }
        entityManager.flush();
        entityManager.clear();

        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        Page<Event> page = eventRepository.findAll(PageRequest.of(0, 50));
        int totalInvitees =
                page.getContent().stream().mapToInt(e -> e.getInvitedUsers().size()).sum();

        assertEquals(10, totalInvitees);
        // 1 query for events page + 1 batch IN(...) query for invitees (total <= 2, not 1 + 5).
        assertTrue(
                stats.getPrepareStatementCount() <= 2,
                "Expected <= 2 queries, got " + stats.getPrepareStatementCount());
    }

    @Test
    void vehicleMonthBookingsUseSingleEntityGraphQuery() {
        Vehicle car = vehicleRepository.saveAndFlush(new Vehicle("Family Car"));
        LocalDate start = LocalDate.of(2027, 3, 1);

        for (int i = 0; i < 5; i++) {
            AppUser driver = userRepository.saveAndFlush(new AppUser("driver_" + i, "hash"));
            bookingRepository.save(
                    new VehicleBooking(
                            car, driver, start.plusDays(i), VehicleBooking.Slot.MORNING));
        }
        entityManager.flush();
        entityManager.clear();

        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        List<VehicleBooking> bookings =
                bookingRepository.findByDateBetweenOrderByDateAsc(start, start.plusDays(10));
        long distinctDrivers =
                bookings.stream()
                        .map(b -> b.getUser().getUsername() + ":" + b.getVehicle().getName())
                        .distinct()
                        .count();

        assertEquals(5, distinctDrivers);
        assertEquals(1, stats.getPrepareStatementCount());
    }

    @Test
    void paginatedTasksUseEntityGraphInsteadOfNPlusOne() {
        LocalDate baseDate = LocalDate.of(2027, 4, 1);
        for (int i = 0; i < 5; i++) {
            AppUser owner = userRepository.saveAndFlush(new AppUser("task_u_" + i, "hash"));
            taskRepository.save(new OneTimeTask("Task " + i, "Desc", owner, baseDate.plusDays(i)));
        }
        entityManager.flush();
        entityManager.clear();

        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        Page<BaseTask> page = taskRepository.findAll(PageRequest.of(0, 50));
        long distinctAssignees =
                page.getContent().stream().map(BaseTask::getAssigneeUsername).distinct().count();

        assertEquals(5, distinctAssignees);
        assertEquals(1, stats.getPrepareStatementCount());
    }
}
