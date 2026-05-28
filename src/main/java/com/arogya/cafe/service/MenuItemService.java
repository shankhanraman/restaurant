package com.arogya.cafe.service;

import com.arogya.cafe.dto.MenuItemRequest;
import com.arogya.cafe.dto.MenuItemResponse;
import com.arogya.cafe.entity.Category;
import com.arogya.cafe.entity.MenuItem;
import com.arogya.cafe.exception.DuplicateResourceException;
import com.arogya.cafe.exception.ResourceNotFoundException;
import com.arogya.cafe.mapper.MenuItemMapper;
import com.arogya.cafe.repository.CategoryRepository;
import com.arogya.cafe.repository.MenuItemRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class MenuItemService {

    private final MenuItemRepository repository;
    private final CategoryRepository categoryRepository;
    private final MenuItemMapper mapper;

    @Transactional(readOnly = true)
    public Page<MenuItemResponse> search(Long categoryId, String search, Boolean available, Pageable pageable) {
        Specification<MenuItem> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (available != null) {
                predicates.add(cb.equal(root.get("available"), available));
            }
            if (search != null && !search.isBlank()) {
                String like = "%" + search.toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), like),
                        cb.like(cb.lower(root.get("description")), like)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return repository.findAll(spec, pageable).map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public MenuItemResponse get(Long id) {
        return mapper.toResponse(load(id));
    }

    public MenuItemResponse create(MenuItemRequest request) {
        Category category = loadCategory(request.categoryId());
        if (repository.existsByCategoryIdAndNameIgnoreCase(category.getId(), request.name())) {
            throw new DuplicateResourceException("Menu item already exists in category: " + request.name());
        }
        MenuItem entity = mapper.toEntity(request);
        entity.setCategory(category);
        applyDefaults(entity);
        return mapper.toResponse(repository.save(entity));
    }

    public MenuItemResponse update(Long id, MenuItemRequest request) {
        MenuItem entity = load(id);
        Category category = loadCategory(request.categoryId());
        if (repository.existsByCategoryIdAndNameIgnoreCaseAndIdNot(category.getId(), request.name(), id)) {
            throw new DuplicateResourceException("Menu item already exists in category: " + request.name());
        }
        mapper.updateEntity(entity, request);
        entity.setCategory(category);
        return mapper.toResponse(entity);
    }

    public void delete(Long id) {
        MenuItem entity = load(id);
        repository.delete(entity);
    }

    private void applyDefaults(MenuItem entity) {
        if (entity.getAvailable() == null) entity.setAvailable(true);
        if (entity.getTrackStock() == null) entity.setTrackStock(false);
        if (entity.getLowStockThreshold() == null) entity.setLowStockThreshold(0);
        entity.setStockQuantity(0);
    }

    private MenuItem load(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("MenuItem", id));
    }

    private Category loadCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Category", id));
    }
}
