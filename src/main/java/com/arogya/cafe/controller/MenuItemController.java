package com.arogya.cafe.controller;

import com.arogya.cafe.dto.MenuItemRequest;
import com.arogya.cafe.dto.MenuItemResponse;
import com.arogya.cafe.service.MenuItemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/menu-items")
@RequiredArgsConstructor
@Tag(name = "Menu items", description = "Browse and manage the menu. `stockQuantity` is read-only here — it can only change via inventory/payment flows.")
public class MenuItemController {

    private final MenuItemService service;

    @GetMapping
    @Operation(
            summary = "Search menu items (paged)",
            description = "All filters are optional and combine with AND. `search` matches name or description (case-insensitive)."
    )
    public Page<MenuItemResponse> search(
            @Parameter(description = "Filter by category id") @RequestParam(required = false) Long categoryId,
            @Parameter(description = "Substring match on name or description") @RequestParam(required = false) String search,
            @Parameter(description = "Filter by available flag") @RequestParam(required = false) Boolean available,
            Pageable pageable
    ) {
        return service.search(categoryId, search, available, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a menu item by id")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Found"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    public MenuItemResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @Operation(
            summary = "Create a menu item",
            description = "ADMIN only. `stockQuantity` in the request body is **silently ignored** — new items start at 0; use the inventory endpoints to restock."
    )
    @SecurityRequirement(name = OpenApiSecurity.BEARER)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Caller is not ADMIN"),
            @ApiResponse(responseCode = "404", description = "Category not found"),
            @ApiResponse(responseCode = "409", description = "Name already exists in this category")
    })
    public ResponseEntity<MenuItemResponse> create(@Valid @RequestBody MenuItemRequest request) {
        MenuItemResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/menu-items/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a menu item", description = "ADMIN only. `stockQuantity` is ignored.")
    @SecurityRequirement(name = OpenApiSecurity.BEARER)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Caller is not ADMIN"),
            @ApiResponse(responseCode = "404", description = "Menu item or category not found"),
            @ApiResponse(responseCode = "409", description = "Name collision in target category")
    })
    public MenuItemResponse update(@PathVariable Long id, @Valid @RequestBody MenuItemRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a menu item", description = "ADMIN only.")
    @SecurityRequirement(name = OpenApiSecurity.BEARER)
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Caller is not ADMIN"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
