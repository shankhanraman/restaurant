package com.arogya.cafe.service;

import com.arogya.cafe.dto.MenuItemResponse;
import com.arogya.cafe.dto.StockMovementResponse;
import com.arogya.cafe.entity.MenuItem;
import com.arogya.cafe.entity.StockMovement;
import com.arogya.cafe.entity.StockReason;
import com.arogya.cafe.exception.InsufficientStockException;
import com.arogya.cafe.exception.ResourceNotFoundException;
import com.arogya.cafe.mapper.MenuItemMapper;
import com.arogya.cafe.repository.MenuItemRepository;
import com.arogya.cafe.repository.StockMovementRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class InventoryService {

    private final MenuItemRepository menuItemRepository;
    private final StockMovementRepository movementRepository;
    private final MenuItemMapper menuItemMapper;

    public StockMovementResponse restock(Long itemId, int quantity, String note, Long actorUserId) {
        if (quantity <= 0) {
            throw new IllegalStateException("Restock quantity must be positive");
        }
        return toResponse(applyDelta(itemId, quantity, StockReason.RESTOCK, note, null, actorUserId));
    }

    public StockMovementResponse adjust(Long itemId, int delta, String note, Long actorUserId) {
        if (delta == 0) {
            throw new IllegalStateException("Adjustment delta must be non-zero");
        }
        return toResponse(applyDelta(itemId, delta, StockReason.ADJUSTMENT, note, null, actorUserId));
    }

    public StockMovement applyDelta(Long itemId, int delta, StockReason reason,
                                    String note, Long orderId, Long actorUserId) {
        MenuItem item = menuItemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> ResourceNotFoundException.of("MenuItem", itemId));

        if (!Boolean.TRUE.equals(item.getTrackStock())) {
            throw new IllegalStateException("Stock tracking is disabled for item " + itemId);
        }

        int newQty = item.getStockQuantity() + delta;
        if (newQty < 0) {
            throw new InsufficientStockException(
                    "Insufficient stock for item " + itemId
                            + " (have " + item.getStockQuantity() + ", requested " + (-delta) + ")");
        }
        item.setStockQuantity(newQty);

        StockMovement movement = new StockMovement();
        movement.setMenuItem(item);
        movement.setDelta(delta);
        movement.setReason(reason);
        movement.setOrderId(orderId);
        movement.setActorUserId(actorUserId);
        movement.setNote(note);
        return movementRepository.save(movement);
    }

    @Transactional(readOnly = true)
    public Page<StockMovementResponse> searchMovements(Long itemId, StockReason reason,
                                                       Instant from, Instant to, Pageable pageable) {
        Specification<StockMovement> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (itemId != null) {
                predicates.add(cb.equal(root.get("menuItem").get("id"), itemId));
            }
            if (reason != null) {
                predicates.add(cb.equal(root.get("reason"), reason));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), to));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return movementRepository.findAll(spec, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public List<MenuItemResponse> lowStock() {
        return menuItemRepository.findLowStock().stream()
                .map(menuItemMapper::toResponse)
                .toList();
    }

    private StockMovementResponse toResponse(StockMovement m) {
        return new StockMovementResponse(
                m.getId(),
                m.getMenuItem().getId(),
                m.getMenuItem().getName(),
                m.getDelta(),
                m.getReason(),
                m.getOrderId(),
                m.getActorUserId(),
                m.getNote(),
                m.getCreatedAt()
        );
    }
}
