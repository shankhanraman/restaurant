package com.arogya.cafe.service;

import com.arogya.cafe.dto.PaymentRequest;
import com.arogya.cafe.dto.PaymentResponse;
import com.arogya.cafe.entity.*;
import com.arogya.cafe.exception.DuplicateResourceException;
import com.arogya.cafe.exception.ResourceNotFoundException;
import com.arogya.cafe.repository.OrderRepository;
import com.arogya.cafe.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Transactional
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final InventoryService inventoryService;

    public PaymentResponse record(Long orderId, PaymentRequest request, Long actorUserId) {
        if (paymentRepository.existsByOrderId(orderId)) {
            throw new DuplicateResourceException("Payment already exists for order " + orderId);
        }
        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> ResourceNotFoundException.of("Order", orderId));

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new IllegalStateException("Cannot pay a cancelled order");
        }

        // Decrement stock for tracked items. If any fails, InsufficientStockException
        // propagates and rolls back this whole transaction — no Payment row persists.
        for (OrderItem item : order.getItems()) {
            MenuItem mi = item.getMenuItem();
            if (Boolean.TRUE.equals(mi.getTrackStock())) {
                inventoryService.applyDelta(
                        mi.getId(),
                        -item.getQuantity(),
                        StockReason.SALE,
                        null,
                        order.getId(),
                        actorUserId);
            }
        }

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getTotal());
        payment.setMethod(request.method());
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setProviderRef(request.providerRef());
        payment.setPaidAt(Instant.now());
        Payment saved = paymentRepository.save(payment);

        return toResponse(saved);
    }

    private PaymentResponse toResponse(Payment p) {
        return new PaymentResponse(
                p.getId(), p.getOrder().getId(), p.getAmount(),
                p.getMethod(), p.getStatus(), p.getProviderRef(),
                p.getPaidAt(), p.getCreatedAt());
    }
}
