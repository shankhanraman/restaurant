package com.arogya.cafe.service;

import com.arogya.cafe.dto.CreateOrderRequest;
import com.arogya.cafe.dto.OrderItemResponse;
import com.arogya.cafe.dto.OrderResponse;
import com.arogya.cafe.entity.*;
import com.arogya.cafe.event.OrderStateChangedEvent;
import com.arogya.cafe.exception.ForbiddenException;
import com.arogya.cafe.exception.IllegalOrderTransitionException;
import com.arogya.cafe.exception.ResourceNotFoundException;
import com.arogya.cafe.repository.MenuItemRepository;
import com.arogya.cafe.repository.OrderRepository;
import com.arogya.cafe.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional
public class OrderService {

    private static final BigDecimal TAX_RATE = new BigDecimal("0.05");

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final MenuItemRepository menuItemRepository;
    private final ApplicationEventPublisher events;

    public OrderResponse place(CreateOrderRequest request, Long customerId) {
        User customer = userRepository.findById(customerId)
                .orElseThrow(() -> ResourceNotFoundException.of("User", customerId));

        Order order = new Order();
        order.setCustomer(customer);
        order.setStatus(OrderStatus.PLACED);
        order.setPlacedAt(Instant.now());

        BigDecimal subtotal = BigDecimal.ZERO;
        for (CreateOrderRequest.LineItem li : request.items()) {
            MenuItem menuItem = menuItemRepository.findById(li.menuItemId())
                    .orElseThrow(() -> ResourceNotFoundException.of("MenuItem", li.menuItemId()));
            if (!Boolean.TRUE.equals(menuItem.getAvailable())) {
                throw new IllegalStateException("Menu item not available: " + menuItem.getId());
            }
            if (Boolean.TRUE.equals(menuItem.getTrackStock()) && menuItem.getStockQuantity() <= 0) {
                throw new IllegalStateException("Menu item out of stock: " + menuItem.getId());
            }

            BigDecimal qty = BigDecimal.valueOf(li.quantity());
            BigDecimal lineTotal = menuItem.getPrice().multiply(qty).setScale(2, RoundingMode.HALF_UP);

            OrderItem item = new OrderItem();
            item.setMenuItem(menuItem);
            item.setItemNameSnapshot(menuItem.getName());
            item.setUnitPriceSnapshot(menuItem.getPrice());
            item.setQuantity(li.quantity());
            item.setLineTotal(lineTotal);
            order.addItem(item);

            subtotal = subtotal.add(lineTotal);
        }

        BigDecimal tax = subtotal.multiply(TAX_RATE).setScale(2, RoundingMode.HALF_UP);
        order.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        order.setTax(tax);
        order.setTotal(subtotal.add(tax).setScale(2, RoundingMode.HALF_UP));

        Order saved = orderRepository.saveAndFlush(order);
        events.publishEvent(new OrderStateChangedEvent(
                saved.getId(), saved.getOrderNumber(), customer.getId(),
                null, OrderStatus.PLACED, Instant.now()));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> listMine(Long customerId, Pageable pageable) {
        return orderRepository.findByCustomerIdOrderByPlacedAtDesc(customerId, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public OrderResponse get(Long orderId, Long requesterUserId, boolean isStaffOrAdmin) {
        Order order = load(orderId);
        if (!isStaffOrAdmin && !order.getCustomer().getId().equals(requesterUserId)) {
            throw new ForbiddenException("Not your order");
        }
        return toResponse(order);
    }

    public OrderResponse transition(Long orderId, OrderStatus next) {
        Order order = load(orderId);
        OrderStatus from = order.getStatus();
        if (!from.canTransitionTo(next)) {
            throw new IllegalOrderTransitionException(from, next);
        }
        Instant now = Instant.now();
        order.setStatus(next);
        switch (next) {
            case ACCEPTED -> order.setAcceptedAt(now);
            case READY    -> order.setReadyAt(now);
            case SERVED   -> order.setServedAt(now);
            case CANCELLED -> order.setCancelledAt(now);
            default -> { /* PREPARING has no dedicated timestamp in the schema */ }
        }
        events.publishEvent(new OrderStateChangedEvent(
                order.getId(), order.getOrderNumber(), order.getCustomer().getId(),
                from, next, now));
        return toResponse(order);
    }

    Order load(Long id) {
        return orderRepository.findByIdWithItems(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Order", id));
    }

    OrderResponse toResponse(Order o) {
        List<OrderItemResponse> items = o.getItems().stream()
                .map(i -> new OrderItemResponse(
                        i.getId(),
                        i.getMenuItem().getId(),
                        i.getItemNameSnapshot(),
                        i.getUnitPriceSnapshot(),
                        i.getQuantity(),
                        i.getLineTotal()))
                .toList();
        return new OrderResponse(
                o.getId(), o.getOrderNumber(), o.getCustomer().getId(), o.getStatus(),
                o.getSubtotal(), o.getTax(), o.getTotal(),
                o.getPlacedAt(), o.getAcceptedAt(), o.getReadyAt(), o.getServedAt(),
                o.getCancelledAt(), o.getCancelReason(), items);
    }
}
