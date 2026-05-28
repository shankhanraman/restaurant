package com.arogya.cafe.controller;

import com.arogya.cafe.AbstractIntegrationTest;
import com.arogya.cafe.entity.MenuItem;
import com.arogya.cafe.repository.CategoryRepository;
import com.arogya.cafe.repository.MenuItemRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class InventoryIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CategoryRepository categoryRepository;
    @Autowired MenuItemRepository menuItemRepository;

    private Long itemId;

    @BeforeEach
    @Transactional
    void seedTrackedItem() {
        var category = categoryRepository.findByNameIgnoreCase("Pastries").orElseThrow();
        MenuItem item = new MenuItem();
        item.setCategory(category);
        item.setName("Tracked Test Item " + System.nanoTime());
        item.setPrice(new BigDecimal("50.00"));
        item.setAvailable(true);
        item.setTrackStock(true);
        item.setStockQuantity(0);
        item.setLowStockThreshold(5);
        itemId = menuItemRepository.saveAndFlush(item).getId();
    }

    @Test
    void restockIncreasesStockAndLogsMovement() throws Exception {
        String adminToken = loginAdmin();

        ObjectNode body = json.createObjectNode().put("quantity", 20).put("note", "initial");

        mvc.perform(post("/api/v1/inventory/" + itemId + "/restock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.delta").value(20))
                .andExpect(jsonPath("$.reason").value("RESTOCK"));

        mvc.perform(get("/api/v1/menu-items/" + itemId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(20));

        mvc.perform(get("/api/v1/inventory/movements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("itemId", itemId.toString())
                        .param("reason", "RESTOCK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].delta").value(20));
    }

    @Test
    void customerCannotAccessInventory() throws Exception {
        String email = "inv-cust-" + System.nanoTime() + "@test.local";
        registerCustomer(email, "secret12345");
        String customerToken = login(email, "secret12345");

        ObjectNode body = json.createObjectNode().put("quantity", 5).put("note", "nope");

        mvc.perform(post("/api/v1/inventory/" + itemId + "/restock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void negativeAdjustmentBelowZeroReturns409() throws Exception {
        String adminToken = loginAdmin();

        ObjectNode body = json.createObjectNode().put("delta", -10).put("note", "shrinkage");

        mvc.perform(post("/api/v1/inventory/" + itemId + "/adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("Insufficient stock")));
    }

    @Test
    void lowStockListUpdatesAfterRestock() throws Exception {
        String adminToken = loginAdmin();

        mvc.perform(get("/api/v1/inventory/low-stock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + itemId + ")]", hasSize(1)));

        ObjectNode body = json.createObjectNode().put("quantity", 50).put("note", "bulk");
        mvc.perform(post("/api/v1/inventory/" + itemId + "/restock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/v1/inventory/low-stock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + itemId + ")]", hasSize(0)));
    }

    private String loginAdmin() throws Exception {
        return login("admin@arogya-cafe.local", "admin123");
    }

    private void registerCustomer(String email, String password) throws Exception {
        ObjectNode body = json.createObjectNode()
                .put("email", email).put("password", password).put("displayName", "Inv Test");
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isCreated());
    }

    private String login(String email, String password) throws Exception {
        ObjectNode body = json.createObjectNode().put("email", email).put("password", password);
        MvcResult result = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = json.readTree(result.getResponse().getContentAsString());
        return node.get("token").asText();
    }
}
