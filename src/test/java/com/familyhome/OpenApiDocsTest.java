package com.familyhome;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiDocsTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void openApiDocsExposeCleanParametersSecurityAndSchemas() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/csrf'].get.parameters").doesNotExist())
                .andExpect(jsonPath("$.paths['/csrf'].get.security").isEmpty())
                .andExpect(
                        jsonPath("$.paths['/tasks'].get.parameters[*].name")
                                .value(hasItems("page", "size", "sort")))
                .andExpect(
                        jsonPath("$.paths['/tasks'].get.parameters[*].name")
                                .value(not(hasItem("pageable"))))
                .andExpect(
                        jsonPath("$.paths['/events'].get.parameters[*].name")
                                .value(hasItems("page", "size", "sort")))
                .andExpect(
                        jsonPath("$.paths['/events'].get.parameters[*].name")
                                .value(not(hasItem("pageable"))))
                .andExpect(
                        jsonPath("$.paths['/shopping-items'].get.parameters[*].name")
                                .value(hasItems("page", "size", "sort")))
                .andExpect(
                        jsonPath("$.paths['/shopping-items'].get.parameters[*].name")
                                .value(not(hasItem("pageable"))))
                .andExpect(jsonPath("$.components.securitySchemes.basicAuth.scheme").value("basic"))
                .andExpect(jsonPath("$.security[0].basicAuth").exists())
                .andExpect(
                        jsonPath("$.paths['/vehicles/bookings'].get.parameters[0].example")
                                .value("2026-04"))
                .andExpect(
                        jsonPath(
                                        "$.components.schemas.ShoppingItemRequest.properties.quantity.minimum")
                                .value(1))
                .andExpect(
                        jsonPath("$.components.schemas.ShoppingItemRequest.required")
                                .value(hasItem("quantity")))
                .andExpect(
                        jsonPath("$.components.schemas.TaskRequest.properties.assigneeId.minimum")
                                .value(1))
                .andExpect(
                        jsonPath("$.components.schemas.BookingRequest.properties.vehicleId.minimum")
                                .value(1))
                .andExpect(
                        jsonPath(
                                        "$.paths['/tasks'].get.responses['200'].content['application/json']")
                                .exists());
    }
}
