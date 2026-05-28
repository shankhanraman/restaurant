package com.arogya.cafe.service;

import com.arogya.cafe.dto.CategoryRequest;
import com.arogya.cafe.dto.CategoryResponse;
import com.arogya.cafe.entity.Category;
import com.arogya.cafe.exception.DuplicateResourceException;
import com.arogya.cafe.exception.ResourceNotFoundException;
import com.arogya.cafe.mapper.CategoryMapper;
import com.arogya.cafe.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class CategoryService {

    private final CategoryRepository repository;
    private final CategoryMapper mapper;

    @Transactional(readOnly = true)
    public Page<CategoryResponse> list(Pageable pageable) {
        return repository.findAll(pageable).map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public CategoryResponse get(Long id) {
        return mapper.toResponse(load(id));
    }

    public CategoryResponse create(CategoryRequest request) {
        if (repository.existsByNameIgnoreCase(request.name())) {
            throw new DuplicateResourceException("Category name already exists: " + request.name());
        }
        Category entity = mapper.toEntity(request);
        if (entity.getSortOrder() == null) entity.setSortOrder(0);
        if (entity.getActive() == null) entity.setActive(true);
        return mapper.toResponse(repository.save(entity));
    }

    public CategoryResponse update(Long id, CategoryRequest request) {
        Category entity = load(id);
        if (!entity.getName().equalsIgnoreCase(request.name())
                && repository.existsByNameIgnoreCase(request.name())) {
            throw new DuplicateResourceException("Category name already exists: " + request.name());
        }
        mapper.updateEntity(entity, request);
        return mapper.toResponse(entity);
    }

    public void delete(Long id) {
        Category entity = load(id);
        repository.delete(entity);
    }

    private Category load(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Category", id));
    }
}
