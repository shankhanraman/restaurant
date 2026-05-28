package com.arogya.cafe.controller;

import com.arogya.cafe.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class AuthFlowIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private String adminEmail = "admin@arogya-cafe.local";
    private String adminPassword = "admin123";

    @Test
    void registerThenLoginThenAccessProtectedEndpoint() throws Exception {
        String email = "customer-" + System.nanoTime() + "@test.local";
        String password = "secret12345";

        ObjectNode registerBody = json.createObjectNode()
                .put("email", email)
                .put("password", password)
                .put("displayName", "Test Customer");

        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody.toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));

        String token = loginAndGetToken(email, password);

        mvc.perform(get("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void customerHittingAdminEndpointReturns403() throws Exception {
        String email = "blocked-" + System.nanoTime() + "@test.local";
        String password = "secret12345";

        register(email, password);
        String token = loginAndGetToken(email, password);

        ObjectNode catBody = json.createObjectNode()
                .put("name", "Forbidden Cat " + System.nanoTime())
                .put("sortOrder", 100)
                .put("active", true);

        mvc.perform(post("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(catBody.toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanAccessAdminEndpoint() throws Exception {
        String token = loginAndGetToken(adminEmail, adminPassword);

        ObjectNode catBody = json.createObjectNode()
                .put("name", "Admin Created " + System.nanoTime())
                .put("sortOrder", 200)
                .put("active", true);

        mvc.perform(post("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(catBody.toString()))
                .andExpect(status().isCreated());
    }

    @Test
    void wrongPasswordReturns401() throws Exception {
        ObjectNode body = json.createObjectNode()
                .put("email", adminEmail)
                .put("password", "definitely-wrong");

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousHittingAdminEndpointReturns401() throws Exception {
        ObjectNode body = json.createObjectNode()
                .put("name", "Anon Cat " + System.nanoTime());

        mvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isUnauthorized());
    }

    private void register(String email, String password) throws Exception {
        ObjectNode body = json.createObjectNode()
                .put("email", email)
                .put("password", password)
                .put("displayName", "User");
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isCreated());
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        ObjectNode body = json.createObjectNode()
                .put("email", email)
                .put("password", password);
        MvcResult result = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = json.readTree(result.getResponse().getContentAsString());
        return node.get("token").asText();
    }
}
