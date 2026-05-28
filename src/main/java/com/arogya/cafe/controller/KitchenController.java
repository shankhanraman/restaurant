package com.arogya.cafe.controller;

import com.arogya.cafe.dto.OrderResponse;
import com.arogya.cafe.entity.OrderStatus;
import com.arogya.cafe.service.KitchenService;
import com.arogya.cafe.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/kitchen")
@RequiredArgsConstructor
@Tag(
        name = "Kitchen",
        description = "Kitchen workflow. STAFF or ADMIN only. State machine: PLACED → ACCEPTED → PREPARING → READY → SERVED. CANCELLED is reachable from PLACED/ACCEPTED/PREPARING."
)
@SecurityRequirement(name = OpenApiSecurity.BEARER)
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
        @ApiResponse(responseCode = "403", description = "Caller is not STAFF/ADMIN"),
        @ApiResponse(responseCode = "404", description = "Order not found"),
        @ApiResponse(responseCode = "409", description = "Illegal state transition for current order status")
})
public class KitchenController {

    private final KitchenService kitchenService;
    private final OrderService orderService;

    @GetMapping("/queue")
    @Operation(summary = "Active kitchen queue", description = "Orders in PLACED, ACCEPTED, PREPARING, or READY — ordered by placement time.")
    public List<OrderResponse> queue() {
        return kitchenService.queue();
    }

    @PostMapping("/orders/{id}/accept")
    @Operation(summary = "Accept a PLACED order (→ ACCEPTED)")
    public OrderResponse accept(@PathVariable Long id) {
        return orderService.transition(id, OrderStatus.ACCEPTED);
    }

    @PostMapping("/orders/{id}/start")
    @Operation(summary = "Start preparing an ACCEPTED order (→ PREPARING)")
    public OrderResponse start(@PathVariable Long id) {
        return orderService.transition(id, OrderStatus.PREPARING);
    }

    @PostMapping("/orders/{id}/ready")
    @Operation(summary = "Mark a PREPARING order as READY")
    public OrderResponse ready(@PathVariable Long id) {
        return orderService.transition(id, OrderStatus.READY);
    }

    @PostMapping("/orders/{id}/serve")
    @Operation(summary = "Serve a READY order (→ SERVED, terminal)")
    public OrderResponse serve(@PathVariable Long id) {
        return orderService.transition(id, OrderStatus.SERVED);
    }
}
