package com.barcodeshop.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class CategoryDtos {
    private CategoryDtos() {}

    public record CreateCategoryRequest(
            @NotBlank @Size(min = 1, max = 120) String name,
            UUID parentId
    ) {}

    public record UpdateCategoryRequest(
            @Size(min = 1, max = 120) String name,
            UUID parentId,
            Boolean active
    ) {}

    public record CategoryResponse(
            UUID id,
            String name,
            String slug,
            UUID parentId,
            boolean active,
            long productCount
    ) {}
}
