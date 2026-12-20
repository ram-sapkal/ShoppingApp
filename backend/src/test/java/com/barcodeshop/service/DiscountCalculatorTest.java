package com.barcodeshop.service;

import com.barcodeshop.domain.entity.Brand;
import com.barcodeshop.domain.entity.Product;
import com.barcodeshop.domain.enums.DiscountSource;
import com.barcodeshop.domain.enums.DiscountType;
import com.barcodeshop.dto.ProductDtos;
import com.barcodeshop.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class DiscountCalculatorTest {

    @Test
    void brandDiscountWinsWhenHigherThanProductDiscount() {
        Brand brand = new Brand();
        brand.setDiscountType(DiscountType.PERCENTAGE);
        brand.setDiscountValue(new BigDecimal("25"));
        brand.setDiscountActive(true);

        Product p = new Product();
        p.setBrand(brand);
        p.setPrice(new BigDecimal("200.00"));
        p.setDiscountType(DiscountType.PERCENTAGE);
        p.setDiscountValue(new BigDecimal("10"));
        p.setDiscountActive(true);

        ProductDtos.PricingSummary summary = DiscountCalculator.calculatePricing(p, Instant.now());
        assertEquals(DiscountSource.BRAND, summary.discountSource());
        assertEquals(new BigDecimal("50.00"), summary.effectiveDiscountAmount());
        assertEquals(new BigDecimal("150.00"), summary.finalPrice());
    }

    @Test
    void excludedProductIgnoresBrandDiscount() {
        Brand brand = new Brand();
        brand.setDiscountType(DiscountType.PERCENTAGE);
        brand.setDiscountValue(new BigDecimal("30"));
        brand.setDiscountActive(true);

        Product p = new Product();
        p.setBrand(brand);
        p.setPrice(new BigDecimal("100.00"));
        p.setExcludeBrandDiscount(true);

        ProductDtos.PricingSummary summary = DiscountCalculator.calculatePricing(p, Instant.now());
        assertEquals(DiscountSource.NONE, summary.discountSource());
        assertEquals(new BigDecimal("100.00"), summary.finalPrice());
    }

    @Test
    void fixedDiscountCannotMakeFinalPriceNegative() {
        Brand brand = new Brand();
        brand.setDiscountType(DiscountType.FIXED);
        brand.setDiscountValue(new BigDecimal("500.00"));
        brand.setDiscountActive(true);

        Product p = new Product();
        p.setBrand(brand);
        p.setPrice(new BigDecimal("120.00"));

        ProductDtos.PricingSummary summary = DiscountCalculator.calculatePricing(p, Instant.now());
        assertEquals(new BigDecimal("0.00"), summary.finalPrice());
        assertEquals(new BigDecimal("120.00"), summary.effectiveDiscountAmount());
    }

    @Test
    void expiredBrandDiscountIsIgnored() {
        Brand brand = new Brand();
        brand.setDiscountType(DiscountType.PERCENTAGE);
        brand.setDiscountValue(new BigDecimal("50"));
        brand.setDiscountActive(true);
        brand.setDiscountEndsAt(Instant.now().minusSeconds(60));

        Product p = new Product();
        p.setBrand(brand);
        p.setPrice(new BigDecimal("100.00"));

        ProductDtos.PricingSummary summary = DiscountCalculator.calculatePricing(p, Instant.now());
        assertEquals(DiscountSource.NONE, summary.discountSource());
        assertEquals(new BigDecimal("100.00"), summary.finalPrice());
    }

    @Test
    void rejectsPercentageOverHundred() {
        assertThrows(ApiException.class, () -> DiscountCalculator.validateDiscountRule(
                DiscountType.PERCENTAGE, new BigDecimal("101"), true, null, null));
    }
}
