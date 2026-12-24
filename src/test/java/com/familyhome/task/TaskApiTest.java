package com.familyhome.task;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class TaskApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void everyoneCanSeeTaskButOnlyAssigneeCanCompleteIt() throws Exception {
        long assigneeId = createTestMember("assigned_member");
        createTestMember("viewer_member");

        // the admin creates a task and assigns it to the first member
        String response =
                mockMvc.perform(
                                post("/tasks")
                                        .with(httpBasic("admin", "TestBootstrap123!"))
                                        .with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "name": "Shopping",
                                                  "type": "WEEKLY",
                                                  "days": ["SUNDAY"],
                                                  "description": "Buy milk",
                                                  "assigneeId": %d
                                                }
                                                """
                                                        .formatted(assigneeId)))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        Number taskId = JsonPath.read(response, "$[0].id");

        // another family member sees the shared weekly task
        mockMvc.perform(get("/tasks").with(httpBasic("viewer_member", "MemberPass123!")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Shopping"))
                .andExpect(jsonPath("$.content[0].day").value("SUNDAY"))
                .andExpect(jsonPath("$.content[0].owner").doesNotExist())
                .andExpect(jsonPath("$.page.totalElements").isNumber());

        // the same family member cannot mark as complete
        mockMvc.perform(
                        patch("/tasks/" + taskId + "/complete")
                                .with(httpBasic("viewer_member", "MemberPass123!"))
                                .with(csrf()))
                .andExpect(status().isForbidden());

        // the blocked attempt does not change the task's status
        mockMvc.perform(get("/tasks/" + taskId).with(httpBasic("viewer_member", "MemberPass123!")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(false));

        // the assignee themselves can mark as complete
        mockMvc.perform(
                        patch("/tasks/" + taskId + "/complete")
                                .with(httpBasic("assigned_member", "MemberPass123!"))
                                .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));
    }

    @Test
    void memberCannotCreateUpdateOrDeleteTasksWhileAdminCan() throws Exception {
        long assigneeId = createTestMember("viewer_member");

        String createBody =
                """
                {
                  "name": "Initial task",
                  "type": "ONETIME",
                  "taskDate": "2099-12-10",
                  "description": "Original",
                  "assigneeId": %d
                }
                """
                        .formatted(assigneeId);

        String response =
                mockMvc.perform(
                                post("/tasks")
                                        .with(httpBasic("admin", "TestBootstrap123!"))
                                        .with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(createBody))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        Number taskId = JsonPath.read(response, "$[0].id");

        String updateBody =
                """
                {
                  "name": "Updated task",
                  "type": "ONETIME",
                  "taskDate": "2099-12-15",
                  "description": "Changed",
                  "assigneeId": %d
                }
                """
                        .formatted(assigneeId);

        mockMvc.perform(
                        post("/tasks")
                                .with(httpBasic("viewer_member", "MemberPass123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        put("/tasks/" + taskId)
                                .with(httpBasic("viewer_member", "MemberPass123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updateBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        delete("/tasks/" + taskId)
                                .with(httpBasic("viewer_member", "MemberPass123!"))
                                .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        put("/tasks/" + taskId)
                                .with(httpBasic("admin", "TestBootstrap123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated task"))
                .andExpect(jsonPath("$.taskDate").value("2099-12-15"));

        mockMvc.perform(
                        delete("/tasks/" + taskId)
                                .with(httpBasic("admin", "TestBootstrap123!"))
                                .with(csrf()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/tasks/" + taskId).with(httpBasic("admin", "TestBootstrap123!")))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidSortPropertyReturnsBadRequest() throws Exception {
        mockMvc.perform(
                        get("/tasks?sort=nonExistentField")
                                .with(httpBasic("admin", "TestBootstrap123!")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid sort property: nonExistentField"));
    }

    private long createTestMember(String username) throws Exception {
        String response =
                mockMvc.perform(
                                post("/members")
                                        .with(httpBasic("admin", "TestBootstrap123!"))
                                        .with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "username": "%s",
                                                  "password": "MemberPass123!"
                                                }
                                                """
                                                        .formatted(username)))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        Number id = JsonPath.read(response, "$.id");
        return id.longValue();
    }
}
