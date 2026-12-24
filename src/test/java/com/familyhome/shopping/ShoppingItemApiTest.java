package com.familyhome.shopping;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
class ShoppingItemApiTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void familyMembersCanManageSharedShoppingItems() throws Exception {
        createTestMember("shopping_member");
        createTestMember("other_shopper");

        // member creates a shopping item
        String response =
                mockMvc.perform(
                                post("/shopping-items")
                                        .with(httpBasic("shopping_member", "MemberPass123!"))
                                        .with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "productName": "Milk",
                                                  "quantity": 2
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        Number itemId = JsonPath.read(response, "$.id");

        // other family member sees the item in the shared list
        mockMvc.perform(get("/shopping-items").with(httpBasic("other_shopper", "MemberPass123!")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].productName").value("Milk"))
                .andExpect(jsonPath("$.content[0].quantity").value(2));

        // he is also allowed to update the quantity
        mockMvc.perform(
                        put("/shopping-items/" + itemId)
                                .with(httpBasic("other_shopper", "MemberPass123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "productName": "Milk",
                                          "quantity": 3
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(3));

        // the first member deletes the item
        mockMvc.perform(
                        delete("/shopping-items/" + itemId)
                                .with(httpBasic("shopping_member", "MemberPass123!"))
                                .with(csrf()))
                .andExpect(status().isNoContent());

        // the item is no longer available to the other member
        mockMvc.perform(
                        get("/shopping-items/" + itemId)
                                .with(httpBasic("other_shopper", "MemberPass123!")))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidInputAndMissingItemAreRejected() throws Exception {
        mockMvc.perform(
                        post("/shopping-items")
                                .with(httpBasic("admin", "TestBootstrap123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "productName": " ",
                                          "quantity": 1
                                        }
                                        """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        post("/shopping-items")
                                .with(httpBasic("admin", "TestBootstrap123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "productName": "Milk",
                                          "quantity": 0
                                        }
                                        """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        put("/shopping-items/999999")
                                .with(httpBasic("admin", "TestBootstrap123!"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "productName": "Milk",
                                          "quantity": 1
                                        }
                                        """))
                .andExpect(status().isNotFound());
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
