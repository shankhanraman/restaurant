package com.arogya.cafe.controller;

import com.arogya.cafe.AbstractIntegrationTest;
import com.arogya.cafe.entity.MenuItem;
import com.arogya.cafe.repository.CategoryRepository;
import com.arogya.cafe.repository.MenuItemRepository;
import com.arogya.cafe.repository.PaymentRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class OrderFlowIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CategoryRepository categoryRepository;
    @Autowired MenuItemRepository menuItemRepository;
    @Autowired PaymentRepository paymentRepository;

    @Test
    void priceSnapshotSurvivesMenuEdit() throws Exception {
        Long itemId = createPlainItem("Snapshot Latte", new BigDecimal("100.00"), false, 0);
        String customer = "snap-" + System.nanoTime() + "@t.local";
        register(customer, "secret12345");
        String custTok = login(customer, "secret12345");

        long orderId = placeOrder(custTok, itemId, 2);

        // Admin edits price
        String admTok = loginAdmin();
        ObjectNode editBody = json.createObjectNode()
                .put("categoryId", menuItemRepository.findById(itemId).orElseThrow().getCategory().getId())
                .put("name", "Snapshot Latte")
                .put("price", 999.99)
                .put("available", true)
                .put("trackStock", false)
                .put("lowStockThreshold", 0);
        mvc.perform(put("/api/v1/menu-items/" + itemId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editBody.toString()))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/orders/" + orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + custTok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].unitPrice").value(100.00))
                .andExpect(jsonPath("$.items[0].itemName").value("Snapshot Latte"));
    }

    @Test
    void totalEqualsSubtotalPlusFivePercentTax() throws Exception {
        Long itemId = createPlainItem("Tax Bagel", new BigDecimal("200.00"), false, 0);
        String customer = "tax-" + System.nanoTime() + "@t.local";
        register(customer, "secret12345");
        String tok = login(customer, "secret12345");

        long orderId = placeOrder(tok, itemId, 3);
        // subtotal = 600.00, tax = 30.00, total = 630.00

        mvc.perform(get("/api/v1/orders/" + orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal").value(600.00))
                .andExpect(jsonPath("$.tax").value(30.00))
                .andExpect(jsonPath("$.total").value(630.00));
    }

    @Test
    void wrongCustomerCannotAccessOthersOrder() throws Exception {
        Long itemId = createPlainItem("Private Mocha", new BigDecimal("50.00"), false, 0);
        String custA = "alice-" + System.nanoTime() + "@t.local";
        String custB = "bob-" + System.nanoTime() + "@t.local";
        register(custA, "secret12345");
        register(custB, "secret12345");
        String tokA = login(custA, "secret12345");
        String tokB = login(custB, "secret12345");

        long orderId = placeOrder(tokA, itemId, 1);

        mvc.perform(get("/api/v1/orders/" + orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokB))
                .andExpect(status().isForbidden());
    }

    @Test
    void fullKitchenLifecyclePlacedToServed() throws Exception {
        Long itemId = createPlainItem("Kitchen Bun", new BigDecimal("80.00"), false, 0);
        String customer = "kt-" + System.nanoTime() + "@t.local";
        register(customer, "secret12345");
        String tok = login(customer, "secret12345");
        long orderId = placeOrder(tok, itemId, 1);

        String adm = loginAdmin();
        expectStatusAfter(adm, orderId, "accept", "ACCEPTED");
        expectStatusAfter(adm, orderId, "start",  "PREPARING");
        expectStatusAfter(adm, orderId, "ready",  "READY");
        expectStatusAfter(adm, orderId, "serve",  "SERVED");
    }

    @Test
    void illegalTransitionReturns409() throws Exception {
        Long itemId = createPlainItem("Illegal Skip", new BigDecimal("80.00"), false, 0);
        String customer = "ill-" + System.nanoTime() + "@t.local";
        register(customer, "secret12345");
        String tok = login(customer, "secret12345");
        long orderId = placeOrder(tok, itemId, 1);

        String adm = loginAdmin();
        // PLACED -> READY is not allowed (must go ACCEPTED -> PREPARING -> READY)
        mvc.perform(post("/api/v1/kitchen/orders/" + orderId + "/ready")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adm))
                .andExpect(status().isConflict());
    }

    @Test
    void insufficientStockRollsBackPayment() throws Exception {
        Long itemId = createPlainItem("Tracked Donut " + System.nanoTime(),
                new BigDecimal("70.00"), true, 2); // stock=0 by default, threshold=2

        // restock to 2 so the order itself can be placed (placement allows >0 stock)
        String adm = loginAdmin();
        ObjectNode restock = json.createObjectNode().put("quantity", 2).put("note", "seed");
        mvc.perform(post("/api/v1/inventory/" + itemId + "/restock")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adm)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restock.toString()))
                .andExpect(status().isCreated());

        String customer = "stk-" + System.nanoTime() + "@t.local";
        register(customer, "secret12345");
        String tok = login(customer, "secret12345");

        // Order qty=5 but only 2 in stock — placement passes, payment must fail.
        long orderId = placeOrder(tok, itemId, 5);

        ObjectNode pay = json.createObjectNode().put("method", "CASH");
        mvc.perform(post("/api/v1/orders/" + orderId + "/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adm)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pay.toString()))
                .andExpect(status().isConflict());

        // No payment row persisted, stock untouched.
        assertThat(paymentRepository.existsByOrderId(orderId)).isFalse();
        assertThat(menuItemRepository.findById(itemId).orElseThrow().getStockQuantity()).isEqualTo(2);
    }

    // ---- helpers ----

    @Transactional
    Long createPlainItem(String name, BigDecimal price, boolean trackStock, int threshold) {
        var category = categoryRepository.findByNameIgnoreCase("Hot Coffee").orElseThrow();
        MenuItem item = new MenuItem();
        item.setCategory(category);
        item.setName(name + " " + System.nanoTime());
        item.setPrice(price);
        item.setAvailable(true);
        item.setTrackStock(trackStock);
        item.setStockQuantity(0);
        item.setLowStockThreshold(threshold);
        return menuItemRepository.saveAndFlush(item).getId();
    }

    private long placeOrder(String token, Long itemId, int qty) throws Exception {
        ArrayNode items = json.createArrayNode();
        items.add(json.createObjectNode().put("menuItemId", itemId).put("quantity", qty));
        ObjectNode body = json.createObjectNode();
        body.set("items", items);
        MvcResult r = mvc.perform(post("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private void expectStatusAfter(String adminToken, long orderId, String action, String expected) throws Exception {
        mvc.perform(post("/api/v1/kitchen/orders/" + orderId + "/" + action)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(expected));
    }

    private void register(String email, String password) throws Exception {
        ObjectNode body = json.createObjectNode()
                .put("email", email).put("password", password).put("displayName", "T");
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isCreated());
    }

    private String loginAdmin() throws Exception {
        return login("admin@arogya-cafe.local", "admin123");
    }

    private String login(String email, String password) throws Exception {
        ObjectNode body = json.createObjectNode().put("email", email).put("password", password);
        MvcResult r = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = json.readTree(r.getResponse().getContentAsString());
        return node.get("token").asText();
    }
}
