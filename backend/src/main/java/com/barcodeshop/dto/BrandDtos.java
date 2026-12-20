package com.barcodeshop.dto;

import com.barcodeshop.domain.enums.DiscountType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class BrandDtos {
    private BrandDtos() {}

    public record CreateBrandRequest(
            @NotBlank @Size(min = 1, max = 120) String name,
            @Size(max = 2000) String description
    ) {}

    public record UpdateBrandRequest(
            @Size(min = 1, max = 120) String name,
            @Size(max = 2000) String description,
            Boolean active
    ) {}

    public record BrandDiscountRequest(
            DiscountType type,
            @DecimalMin("0.00") BigDecimal value,
            boolean active,
            Instant startsAt,
            Instant endsAt,
            @Size(max = 500) String note
    ) {}

    public record DiscountInfo(
            DiscountType type,
            BigDecimal value,
            boolean active,
            boolean currentlyEffective,
            Instant startsAt,
            Instant endsAt
    ) {}

    public record BrandResponse(
            UUID id,
            String name,
            String slug,
            String description,
            boolean active,
            DiscountInfo discount,
            long productCount
    ) {}

    public record BrandDiscountApplyResponse(
            UUID brandId,
            String brandName,
            DiscountInfo discount,
            long affectedProducts,
            long excludedProducts
    ) {}

    public record BrandDiscountPreviewItem(
            UUID productId,
            String barcode,
            String name,
            BigDecimal originalPrice,
            BigDecimal currentFinalPrice,
            BigDecimal previewFinalPrice,
            boolean excludedFromBrandDiscount
    ) {}

    public record BrandDiscountPreviewResponse(
            UUID brandId,
            String brandName,
            List<BrandDiscountPreviewItem> products
    ) {}

    public record BrandDiscountHistoryResponse(
            UUID id,
            UUID brandId,
            UUID changedByUserId,
            DiscountType oldDiscountType,
            BigDecimal oldDiscountValue,
            DiscountType newDiscountType,
            BigDecimal newDiscountValue,
            Instant startsAt,
            Instant endsAt,
            String note,
            Instant changedAt
    ) {}
}
