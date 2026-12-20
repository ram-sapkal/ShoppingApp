package com.barcodeshop.service;

import com.barcodeshop.domain.entity.Brand;
import com.barcodeshop.domain.entity.Product;
import com.barcodeshop.dto.ProductDtos;
import com.barcodeshop.repository.BrandRepository;
import com.barcodeshop.repository.CategoryRepository;
import com.barcodeshop.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

@Service
public class DashboardService {

    private final ProductRepository productRepository;
    private final BrandRepository brandRepository;
    private final CategoryRepository categoryRepository;

    public DashboardService(ProductRepository productRepository,
                            BrandRepository brandRepository,
                            CategoryRepository categoryRepository) {
        this.productRepository = productRepository;
        this.brandRepository = brandRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public ProductDtos.DashboardSummaryResponse getSummary() {
        Instant now = Instant.now();
        List<Product> activeProducts = productRepository.findByActiveTrue();
        List<Brand> activeBrands = brandRepository.findByActiveTrueOrderByNameAsc();

        long brandsWithDiscount = activeBrands.stream()
                .filter(b -> DiscountCalculator.isRuleCurrentlyEffective(
                        b.getDiscountType(), b.getDiscountValue(), b.isDiscountActive(),
                        b.getDiscountStartsAt(), b.getDiscountEndsAt(), now))
                .count();

        BigDecimal totalValue = activeProducts.stream()
                .map(p -> DiscountCalculator.calculatePricing(p, now).finalPrice()
                        .multiply(BigDecimal.valueOf(p.getStockQty())))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        return new ProductDtos.DashboardSummaryResponse(
                productRepository.countByActiveTrue(),
                productRepository.countByActiveTrueAndStockQty(0),
                productRepository.countLowStock(5),
                activeBrands.size(),
                brandsWithDiscount,
                categoryRepository.findByActiveTrueOrderByNameAsc().size(),
                totalValue
        );
    }
}
