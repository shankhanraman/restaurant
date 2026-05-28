package com.arogya.cafe.controller;

import com.arogya.cafe.dto.CreateOrderRequest;
import com.arogya.cafe.dto.OrderResponse;
import com.arogya.cafe.dto.PaymentRequest;
import com.arogya.cafe.dto.PaymentResponse;
import com.arogya.cafe.entity.Role;
import com.arogya.cafe.security.AuthenticatedPrincipal;
import com.arogya.cafe.service.OrderService;
import com.arogya.cafe.service.PaymentService;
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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
@Tag(name = "Orders", description = "Order placement, retrieval, and payment. Authenticated users only.")
@SecurityRequirement(name = OpenApiSecurity.BEARER)
public class OrderController {

    private final OrderService orderService;
    private final PaymentService paymentService;

    @PostMapping
    @Operation(
            summary = "Place a new order",
            description = "Snapshots each line item's name and unit price. Computes subtotal/tax/total server-side (tax = subtotal × 0.05). Does NOT touch stock — stock decrements only on payment success."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Order placed in PLACED state"),
            @ApiResponse(responseCode = "400", description = "Validation failed or item not available / out of stock"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "404", description = "Menu item not found")
    })
    public ResponseEntity<OrderResponse> place(@Valid @RequestBody CreateOrderRequest request,
                                               @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        OrderResponse created = orderService.place(request, principal.userId());
        return ResponseEntity.created(URI.create("/api/v1/orders/" + created.id())).body(created);
    }

    @GetMapping("/mine")
    @Operation(summary = "List the caller's own orders, newest first (paged)")
    public Page<OrderResponse> mine(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal, Pageable pageable) {
        return orderService.listMine(principal.userId(), pageable);
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get an order by id",
            description = "Customers can only read their own orders. STAFF and ADMIN can read any order."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Found"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Customer trying to read someone else's order"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    public OrderResponse get(@PathVariable Long id, @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        boolean isStaffOrAdmin = principal.role() == Role.STAFF || principal.role() == Role.ADMIN;
        return orderService.get(id, principal.userId(), isStaffOrAdmin);
    }

    @PostMapping("/{id}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    @Operation(
            summary = "Record payment for an order",
            description = "STAFF/ADMIN only. On SUCCESS, decrements stock for every line whose menu item has `trackStock=true` and inserts SALE `StockMovement` rows in the same transaction. If any decrement would drive stock below zero, the entire payment is rolled back."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Payment recorded with SUCCESS"),
            @ApiResponse(responseCode = "400", description = "Validation failed or order already cancelled"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
            @ApiResponse(responseCode = "403", description = "Caller is not STAFF/ADMIN"),
            @ApiResponse(responseCode = "404", description = "Order not found"),
            @ApiResponse(responseCode = "409", description = "Payment already exists, or insufficient stock to fulfil")
    })
    public PaymentResponse pay(@PathVariable Long id,
                               @Valid @RequestBody PaymentRequest request,
                               @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return paymentService.record(id, request, principal.userId());
    }
}
