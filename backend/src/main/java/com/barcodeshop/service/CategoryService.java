package com.barcodeshop.service;

import com.barcodeshop.domain.entity.Category;
import com.barcodeshop.dto.CategoryDtos;
import com.barcodeshop.exception.ApiException;
import com.barcodeshop.repository.CategoryRepository;
import com.barcodeshop.repository.ProductRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final AuditLogService auditLogService;

    public CategoryService(CategoryRepository categoryRepository,
                           ProductRepository productRepository,
                           AuditLogService auditLogService) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public CategoryDtos.CategoryResponse create(CategoryDtos.CreateCategoryRequest req, UUID adminId, String ip) {
        String name = req.name().trim();
        String slug = DiscountCalculator.toSlug(name);
        if (categoryRepository.existsByNameIgnoreCase(name) || categoryRepository.existsBySlugIgnoreCase(slug)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_CATEGORY", "A category with this name already exists.");
        }
        Category category = new Category();
        category.setName(name);
        category.setSlug(slug);
        if (req.parentId() != null) {
            category.setParent(getCategoryEntity(req.parentId()));
        }
        category.setActive(true);
        category = categoryRepository.save(category);
        auditLogService.record(adminId, "CATEGORY_CREATE", "categories/" + category.getId(), ip, "SUCCESS", category.getName());
        return toResponse(category);
    }

    @Transactional
    public CategoryDtos.CategoryResponse update(UUID id, CategoryDtos.UpdateCategoryRequest req, UUID adminId, String ip) {
        Category category = getCategoryEntity(id);
        if (req.name() != null && !req.name().isBlank()) {
            String newName = req.name().trim();
            String newSlug = DiscountCalculator.toSlug(newName);
            if (!newName.equalsIgnoreCase(category.getName()) && categoryRepository.existsByNameIgnoreCase(newName)) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_CATEGORY", "A category with this name already exists.");
            }
            if (!newSlug.equalsIgnoreCase(category.getSlug()) && categoryRepository.existsBySlugIgnoreCase(newSlug)) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_CATEGORY", "A category with a conflicting slug already exists.");
            }
            category.setName(newName);
            category.setSlug(newSlug);
        }
        if (req.parentId() != null) {
            if (req.parentId().equals(id)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PARENT", "Category cannot be its own parent.");
            }
            category.setParent(getCategoryEntity(req.parentId()));
        }
        if (req.active() != null) {
            category.setActive(req.active());
        }
        category = categoryRepository.save(category);
        auditLogService.record(adminId, "CATEGORY_UPDATE", "categories/" + id, ip, "SUCCESS", null);
        return toResponse(category);
    }

    @Transactional
    public void delete(UUID id, UUID adminId, String ip) {
        Category category = getCategoryEntity(id);
        if (productRepository.countByCategoryIdAndActiveTrue(id) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "CATEGORY_IN_USE", "Cannot delete a category that has active products.");
        }
        category.setActive(false);
        categoryRepository.save(category);
        auditLogService.record(adminId, "CATEGORY_DELETE", "categories/" + id, ip, "SUCCESS", null);
    }

    @Transactional(readOnly = true)
    public List<CategoryDtos.CategoryResponse> listActive() {
        return categoryRepository.findByActiveTrueOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<CategoryDtos.CategoryResponse> listAll() {
        return categoryRepository.findAllByOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    public Category getCategoryEntity(UUID id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Category not found."));
    }

    private CategoryDtos.CategoryResponse toResponse(Category c) {
        return new CategoryDtos.CategoryResponse(
                c.getId(),
                c.getName(),
                c.getSlug(),
                c.getParent() == null ? null : c.getParent().getId(),
                c.isActive(),
                productRepository.countByCategoryIdAndActiveTrue(c.getId())
        );
    }
}
