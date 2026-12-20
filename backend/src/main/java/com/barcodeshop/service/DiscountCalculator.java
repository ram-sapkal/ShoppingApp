package com.barcodeshop.service;

import com.barcodeshop.domain.entity.Brand;
import com.barcodeshop.domain.entity.Product;
import com.barcodeshop.domain.enums.DiscountSource;
import com.barcodeshop.domain.enums.DiscountType;
import com.barcodeshop.domain.enums.StockStatus;
import com.barcodeshop.dto.ProductDtos;
import com.barcodeshop.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Instant;
import java.util.Locale;

/**
 * Pure BigDecimal discount calculator implementing "Best Discount Wins" with opt-out support.
 */
public final class DiscountCalculator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final int LOW_STOCK_THRESHOLD = 5;

    private DiscountCalculator() {}

    public static void validateDiscountRule(DiscountType type, BigDecimal value, boolean active, Instant startsAt, Instant endsAt) {
        BigDecimal safeValue = value == null ? BigDecimal.ZERO : value;
        if (safeValue.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DISCOUNT", "Discount value cannot be negative.");
        }
        if ((safeValue.compareTo(BigDecimal.ZERO) > 0 || active) && type == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DISCOUNT", "Discount type is required when discount is set.");
        }
        if (type == DiscountType.PERCENTAGE && safeValue.compareTo(HUNDRED) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DISCOUNT", "Percentage discount cannot exceed 100%.");
        }
        if (startsAt != null && endsAt != null && !endsAt.isAfter(startsAt)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DISCOUNT_WINDOW", "Discount end time must be after start time.");
        }
    }

    public static boolean isRuleCurrentlyEffective(DiscountType type, BigDecimal value, boolean active, Instant startsAt, Instant endsAt, Instant now) {
        if (!active || type == null || value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        if (startsAt != null && now.isBefore(startsAt)) {
            return false;
        }
        if (endsAt != null && now.isAfter(endsAt)) {
            return false;
        }
        return true;
    }

    public static BigDecimal computeDiscountAmount(BigDecimal originalPrice, DiscountType type, BigDecimal value, boolean active, Instant startsAt, Instant endsAt, Instant now) {
        if (originalPrice == null || originalPrice.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (!isRuleCurrentlyEffective(type, value, active, startsAt, endsAt, now)) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal amount = (type == DiscountType.PERCENTAGE)
                ? originalPrice.multiply(value).divide(HUNDRED, 2, RoundingMode.HALF_UP)
                : value.setScale(2, RoundingMode.HALF_UP);
        return amount.min(originalPrice.setScale(2, RoundingMode.HALF_UP)).max(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
    }

    public static ProductDtos.PricingSummary calculatePricing(Product product, Instant now) {
        Brand brand = product.getBrand();
        return calculatePricingWithBrandRule(
                product,
                brand.getDiscountType(),
                brand.getDiscountValue(),
                brand.isDiscountActive(),
                brand.getDiscountStartsAt(),
                brand.getDiscountEndsAt(),
                now
        );
    }

    public static ProductDtos.PricingSummary calculatePricingWithBrandRule(
            Product product,
            DiscountType brandType,
            BigDecimal brandValue,
            boolean brandActive,
            Instant brandStartsAt,
            Instant brandEndsAt,
            Instant now) {

        BigDecimal original = product.getPrice().setScale(2, RoundingMode.HALF_UP);

        BigDecimal productAmt = computeDiscountAmount(
                original,
                product.getDiscountType(),
                product.getDiscountValue(),
                product.isDiscountActive(),
                product.getDiscountStartsAt(),
                product.getDiscountEndsAt(),
                now
        );

        BigDecimal brandAmt = product.isExcludeBrandDiscount()
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : computeDiscountAmount(original, brandType, brandValue, brandActive, brandStartsAt, brandEndsAt, now);

        DiscountSource source;
        BigDecimal effectiveAmt;
        if (productAmt.compareTo(BigDecimal.ZERO) == 0 && brandAmt.compareTo(BigDecimal.ZERO) == 0) {
            source = DiscountSource.NONE;
            effectiveAmt = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        } else if (brandAmt.compareTo(productAmt) > 0) {
            source = DiscountSource.BRAND;
            effectiveAmt = brandAmt;
        } else {
            source = DiscountSource.PRODUCT;
            effectiveAmt = productAmt;
        }

        BigDecimal effectivePct = original.compareTo(BigDecimal.ZERO) > 0
                ? effectiveAmt.multiply(HUNDRED).divide(original, 1, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);

        BigDecimal finalPrice = original.subtract(effectiveAmt).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        return new ProductDtos.PricingSummary(
                original,
                productAmt,
                brandAmt,
                effectiveAmt,
                effectivePct,
                source,
                finalPrice
        );
    }

    public static StockStatus toStockStatus(int stockQty) {
        if (stockQty <= 0) return StockStatus.OUT_OF_STOCK;
        if (stockQty <= LOW_STOCK_THRESHOLD) return StockStatus.LOW_STOCK;
        return StockStatus.IN_STOCK;
    }

    public static String toSlug(String input) {
        String normalized = Normalizer.normalize(input.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("[^\\p{ASCII}]", "");
        String slug = normalized
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_NAME", "Name must contain alphanumeric characters.");
        }
        return slug;
    }
}
