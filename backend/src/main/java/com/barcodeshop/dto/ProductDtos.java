package com.barcodeshop.dto;

import com.barcodeshop.domain.enums.DiscountSource;
import com.barcodeshop.domain.enums.DiscountType;
import com.barcodeshop.domain.enums.StockStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ProductDtos {
    private ProductDtos() {}

    public record DiscountInput(
            DiscountType type,
            @DecimalMin("0.00") BigDecimal value,
            boolean active,
            Instant startsAt,
            Instant endsAt
    ) {}

    public record CreateProductRequest(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9\\-_]{3,64}$", message = "Barcode must be 3-64 alphanumeric, dash, or underscore characters") String barcode,
            @NotBlank @Size(min = 1, max = 200) String name,
            @Size(max = 4000) String description,
            @NotNull UUID brandId,
            @NotNull UUID categoryId,
            @Size(max = 40) String size,
            @Min(0) int stockQty,
            @NotNull @DecimalMin("0.00") BigDecimal price,
            @Valid DiscountInput discount,
            boolean excludeBrandDiscount,
            @Size(max = 10) @Valid List<ImageDtos.ImageUploadRequest> images
    ) {}

    public record UpdateProductRequest(
            @Pattern(regexp = "^[A-Za-z0-9\\-_]{3,64}$") String barcode,
            @Size(min = 1, max = 200) String name,
            @Size(max = 4000) String description,
            UUID brandId,
            UUID categoryId,
            @Size(max = 40) String size,
            @Min(0) Integer stockQty,
            @DecimalMin("0.00") BigDecimal price,
            @Valid DiscountInput discount,
            Boolean excludeBrandDiscount,
            Boolean active
    ) {}

    public record StockAdjustRequest(
            @NotBlank @Pattern(regexp = "^(SET|DELTA)$") String mode,
            int qty
    ) {}

    public record BrandRef(UUID id, String name, String slug) {}
    public record CategoryRef(UUID id, String name, String slug) {}

    public record PricingSummary(
            BigDecimal originalPrice,
            BigDecimal productDiscountAmount,
            BigDecimal brandDiscountAmount,
            BigDecimal effectiveDiscountAmount,
            BigDecimal effectiveDiscountPercent,
            DiscountSource discountSource,
            BigDecimal finalPrice
    ) {}

    public record ProductResponse(
            UUID id,
            String barcode,
            String name,
            String description,
            BrandRef brand,
            CategoryRef category,
            String size,
            int stockQty,
            StockStatus stockStatus,
            boolean excludeBrandDiscount,
            boolean active,
            DiscountInput productDiscount,
            PricingSummary pricing,
            ImageDtos.PrimaryImageSummary primaryImage,
            List<ImageDtos.ImageResponse> images,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record FilterFacetsResponse(
            List<String> sizes,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            List<BrandDtos.BrandResponse> brands,
            List<CategoryDtos.CategoryResponse> categories
    ) {}

    public record DashboardSummaryResponse(
            long totalActiveProducts,
            long outOfStockProducts,
            long lowStockProducts,
            long activeBrands,
            long brandsWithActiveDiscount,
            long activeCategories,
            BigDecimal totalInventoryValue
    ) {}
}
