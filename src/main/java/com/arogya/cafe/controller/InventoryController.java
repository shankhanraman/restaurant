package com.arogya.cafe.controller;

import com.arogya.cafe.dto.AdjustRequest;
import com.arogya.cafe.dto.MenuItemResponse;
import com.arogya.cafe.dto.RestockRequest;
import com.arogya.cafe.dto.StockMovementResponse;
import com.arogya.cafe.entity.StockReason;
import com.arogya.cafe.security.AuthenticatedPrincipal;
import com.arogya.cafe.service.InventoryService;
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
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
@Tag(
        name = "Inventory",
        description = "Stock management. STAFF or ADMIN only. Every change appends a `StockMovement` row in the same transaction."
)
@SecurityRequirement(name = OpenApiSecurity.BEARER)
public class InventoryController {

    private final InventoryService service;

    @PostMapping("/{id}/restock")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Restock a tracked item",
            description = "Positive delta. Reason recorded as RESTOCK. Item must have `trackStock=true`."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Movement recorded; stock updated"),
            @ApiResponse(responseCode = "400", description = "Validation failed or item is not tracked"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Caller is not STAFF/ADMIN"),
            @ApiResponse(responseCode = "404", description = "Menu item not found")
    })
    public StockMovementResponse restock(@PathVariable Long id,
                                         @Valid @RequestBody RestockRequest request,
                                         @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return service.restock(id, request.quantity(), request.note(), principal.userId());
    }

    @PostMapping("/{id}/adjust")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Manual stock adjustment",
            description = "Signed delta. Reason recorded as ADJUSTMENT. A non-blank note is required (audit trail)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Movement recorded; stock updated"),
            @ApiResponse(responseCode = "400", description = "Validation failed or item is not tracked"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Caller is not STAFF/ADMIN"),
            @ApiResponse(responseCode = "404", description = "Menu item not found"),
            @ApiResponse(responseCode = "409", description = "Adjustment would drive stock below zero")
    })
    public StockMovementResponse adjust(@PathVariable Long id,
                                        @Valid @RequestBody AdjustRequest request,
                                        @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return service.adjust(id, request.delta(), request.note(), principal.userId());
    }

    @GetMapping("/movements")
    @Operation(summary = "Search stock movements (paged)", description = "All filters optional. `from`/`to` are inclusive/exclusive ISO-8601 instants.")
    public Page<StockMovementResponse> movements(
            @Parameter(description = "Filter by menu item id") @RequestParam(required = false) Long itemId,
            @Parameter(description = "Filter by movement reason") @RequestParam(required = false) StockReason reason,
            @Parameter(description = "Inclusive lower bound (ISO-8601)") @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @Parameter(description = "Exclusive upper bound (ISO-8601)") @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            Pageable pageable
    ) {
        return service.searchMovements(itemId, reason, from, to, pageable);
    }

    @GetMapping("/low-stock")
    @Operation(summary = "List items at or below their low-stock threshold")
    public List<MenuItemResponse> lowStock() {
        return service.lowStock();
    }
}
