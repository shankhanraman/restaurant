package com.arogya.cafe.service;

import com.arogya.cafe.dto.OrderResponse;
import com.arogya.cafe.entity.OrderStatus;
import com.arogya.cafe.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class KitchenService {

    private static final Set<OrderStatus> ACTIVE = Set.of(
            OrderStatus.PLACED, OrderStatus.ACCEPTED, OrderStatus.PREPARING, OrderStatus.READY);

    private final OrderRepository orderRepository;
    private final OrderService orderService;

    public List<OrderResponse> queue() {
        return orderRepository.findByStatusInOrderByPlacedAtAsc(ACTIVE).stream()
                .map(orderService::toResponse)
                .toList();
    }
}
