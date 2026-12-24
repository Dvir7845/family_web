package com.familyhome;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.familyhome.member.AppUser;
import com.familyhome.member.AppUserRepository;
import com.familyhome.task.TaskMaintenanceService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(
        properties = {
            "spring.flyway.locations=classpath:db/migration,classpath:db/postgresql",
            "spring.jpa.hibernate.ddl-auto=validate",
            "app.scheduling.enabled=false",
            "APP_LOGIN_PASSWORD=TestBootstrap123!"
        })
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class PostgresIntegrationTest {

    @Container @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository users;
    @Autowired private TaskMaintenanceService taskMaintenanceService;

    @Test
    void runsAllFlywayMigrationsAndHappyPathApiFlowOnPostgres() throws Exception {
        long adminId = users.findByUsername("admin").orElseThrow().getId();

        mockMvc.perform(
                        post("/tasks")
                                .with(httpBasic("admin", "TestBootstrap123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Trash",
                                          "description": "Take out bins",
                                          "assigneeId": %d,
                                          "type": "WEEKLY",
                                          "days": ["SUNDAY", "WEDNESDAY"]
                                        }
                                        """
                                                .formatted(adminId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(
                        post("/events")
                                .with(httpBasic("admin", "TestBootstrap123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "description": "Family dinner",
                                          "eventDate": "2027-01-15",
                                          "invitedUserIds": [%d]
                                        }
                                        """
                                                .formatted(adminId)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/events").with(httpBasic("admin", "TestBootstrap123!")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].description").value("Family dinner"));

        mockMvc.perform(
                        post("/shopping-items")
                                .with(httpBasic("admin", "TestBootstrap123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "productName": "Milk",
                                          "quantity": 2
                                        }
                                        """))
                .andExpect(status().isCreated());

        AppUser admin = users.findByUsername("admin").orElseThrow();
        admin.changeDriver(true);
        users.saveAndFlush(admin);

        String vehicleResponse =
                mockMvc.perform(
                                post("/vehicles")
                                        .with(httpBasic("admin", "TestBootstrap123!"))
                                        .with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "name": "Family car"
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        long vehicleId = ((Number) JsonPath.read(vehicleResponse, "$.id")).longValue();

        mockMvc.perform(
                        post("/vehicles/bookings")
                                .with(httpBasic("admin", "TestBootstrap123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "vehicleId": %d,
                                          "date": "2099-12-10",
                                          "slot": "MORNING"
                                        }
                                        """
                                                .formatted(vehicleId)))
                .andExpect(status().isCreated());

        // Exercise bulk/native delete & polymorphic maintenance queries on PostgreSQL
        String memberResponse =
                mockMvc.perform(
                                post("/members")
                                        .with(httpBasic("admin", "TestBootstrap123!"))
                                        .with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "username": "pg_member",
                                                  "password": "MemberPass123!"
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        long memberId = ((Number) JsonPath.read(memberResponse, "$.id")).longValue();

        mockMvc.perform(
                        post("/tasks")
                                .with(httpBasic("admin", "TestBootstrap123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Member task",
                                          "description": "Unlinked on delete",
                                          "assigneeId": %d,
                                          "type": "ONETIME",
                                          "taskDate": "2099-12-10"
                                        }
                                        """
                                                .formatted(memberId)))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        post("/events")
                                .with(httpBasic("admin", "TestBootstrap123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "description": "Member event",
                                          "eventDate": "2099-12-11",
                                          "invitedUserIds": [%d]
                                        }
                                        """
                                                .formatted(memberId)))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        delete("/members/" + memberId)
                                .with(httpBasic("admin", "TestBootstrap123!"))
                                .with(csrf()))
                .andExpect(status().isNoContent());

        taskMaintenanceService.deleteAllCompletedOneTimeTasks();
        taskMaintenanceService.resetWeeklyTaskCompletionStatus();
    }
}
