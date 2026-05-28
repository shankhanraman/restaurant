package com.arogya.cafe.controller;

import com.arogya.cafe.AbstractIntegrationTest;
import com.arogya.cafe.repository.CategoryRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class MenuCatalogIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CategoryRepository categoryRepository;

    @Test
    void filterMenuItemsByCategoryReturnsOnlyThatCategory() throws Exception {
        Long hotCoffeeId = categoryRepository.findByNameIgnoreCase("Hot Coffee").orElseThrow().getId();

        mvc.perform(get("/api/v1/menu-items")
                        .param("categoryId", hotCoffeeId.toString())
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$.content[*].categoryId", everyItem(equalTo(hotCoffeeId.intValue()))))
                .andExpect(jsonPath("$.content[*].categoryName", everyItem(equalTo("Hot Coffee"))));
    }

    @Test
    void duplicateCategoryNameReturns409() throws Exception {
        ObjectNode body = json.createObjectNode()
                .put("name", "Hot Coffee")
                .put("sortOrder", 99)
                .put("active", true);

        mvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message", containsString("already exists")));
    }

    @Test
    void stockQuantityInRequestBodyIsIgnoredOnCreate() throws Exception {
        Long categoryId = categoryRepository.findByNameIgnoreCase("Desserts").orElseThrow().getId();

        ObjectNode body = json.createObjectNode()
                .put("categoryId", categoryId)
                .put("name", "Test Cookie " + System.nanoTime())
                .put("description", "should ignore stock from client")
                .put("price", 99.50)
                .put("available", true)
                .put("trackStock", true)
                .put("lowStockThreshold", 5)
                .put("stockQuantity", 9999);

        mvc.perform(post("/api/v1/menu-items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.stockQuantity").value(0))
                .andExpect(jsonPath("$.trackStock").value(true))
                .andExpect(jsonPath("$.lowStockThreshold").value(5));
    }

    @Test
    void missingCategoryReturns404() throws Exception {
        ObjectNode body = json.createObjectNode()
                .put("categoryId", 999_999)
                .put("name", "Ghost Item")
                .put("price", 10.00);

        mvc.perform(post("/api/v1/menu-items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isNotFound());
    }
}
