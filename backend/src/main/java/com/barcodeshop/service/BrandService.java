package com.barcodeshop.service;

import com.barcodeshop.domain.entity.Brand;
import com.barcodeshop.domain.entity.BrandDiscountHistory;
import com.barcodeshop.domain.entity.Product;
import com.barcodeshop.domain.entity.User;
import com.barcodeshop.dto.BrandDtos;
import com.barcodeshop.dto.ProductDtos;
import com.barcodeshop.exception.ApiException;
import com.barcodeshop.repository.BrandDiscountHistoryRepository;
import com.barcodeshop.repository.BrandRepository;
import com.barcodeshop.repository.ProductRepository;
import com.barcodeshop.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class BrandService {

    private final BrandRepository brandRepository;
    private final ProductRepository productRepository;
    private final BrandDiscountHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;

    public BrandService(BrandRepository brandRepository,
                        ProductRepository productRepository,
                        BrandDiscountHistoryRepository historyRepository,
                        UserRepository userRepository,
                        AuditLogService auditLogService) {
        this.brandRepository = brandRepository;
        this.productRepository = productRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public BrandDtos.BrandResponse createBrand(BrandDtos.CreateBrandRequest req, UUID adminId, String ip) {
        String name = req.name().trim();
        String slug = DiscountCalculator.toSlug(name);
        if (brandRepository.existsByNameIgnoreCase(name) || brandRepository.existsBySlugIgnoreCase(slug)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_BRAND", "A brand with this name already exists.");
        }
        Brand brand = new Brand();
        brand.setName(name);
        brand.setSlug(slug);
        brand.setDescription(req.description() == null ? null : req.description().trim());
        brand.setActive(true);
        brand = brandRepository.save(brand);
        auditLogService.record(adminId, "BRAND_CREATE", "brands/" + brand.getId(), ip, "SUCCESS", brand.getName());
        return toResponse(brand, Instant.now());
    }

    @Transactional
    public BrandDtos.BrandResponse updateBrand(UUID brandId, BrandDtos.UpdateBrandRequest req, UUID adminId, String ip) {
        Brand brand = getBrandEntity(brandId);
        if (req.name() != null && !req.name().isBlank()) {
            String newName = req.name().trim();
            String newSlug = DiscountCalculator.toSlug(newName);
            if (!newName.equalsIgnoreCase(brand.getName()) && brandRepository.existsByNameIgnoreCase(newName)) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_BRAND", "A brand with this name already exists.");
            }
            if (!newSlug.equalsIgnoreCase(brand.getSlug()) && brandRepository.existsBySlugIgnoreCase(newSlug)) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_BRAND", "A brand with a conflicting slug already exists.");
            }
            brand.setName(newName);
            brand.setSlug(newSlug);
        }
        if (req.description() != null) {
            brand.setDescription(req.description().trim());
        }
        if (req.active() != null) {
            brand.setActive(req.active());
        }
        brand = brandRepository.save(brand);
        auditLogService.record(adminId, "BRAND_UPDATE", "brands/" + brand.getId(), ip, "SUCCESS", null);
        return toResponse(brand, Instant.now());
    }

    @Transactional
    public BrandDtos.BrandDiscountApplyResponse applyBrandDiscount(UUID brandId,
                                                                   BrandDtos.BrandDiscountRequest req,
                                                                   UUID adminId,
                                                                   String ip) {
        BigDecimal value = req.value() == null ? BigDecimal.ZERO : req.value();
        DiscountCalculator.validateDiscountRule(req.type(), value, req.active(), req.startsAt(), req.endsAt());

        Brand brand = getBrandEntity(brandId);
        User admin = userRepository.findById(adminId).orElse(null);

        BrandDiscountHistory history = new BrandDiscountHistory();
        history.setBrand(brand);
        history.setChangedBy(admin);
        history.setOldDiscountType(brand.getDiscountType());
        history.setOldDiscountValue(brand.getDiscountValue());
        history.setNewDiscountType(req.type());
        history.setNewDiscountValue(value);
        history.setStartsAt(req.startsAt());
        history.setEndsAt(req.endsAt());
        history.setNote(req.note() == null ? null : req.note().trim());
        historyRepository.save(history);

        brand.setDiscountType(req.type());
        brand.setDiscountValue(value);
        brand.setDiscountActive(req.active());
        brand.setDiscountStartsAt(req.startsAt());
        brand.setDiscountEndsAt(req.endsAt());
        brand = brandRepository.save(brand);

        long totalActive = productRepository.countByBrandIdAndActiveTrue(brandId);
        long excluded = productRepository.countByBrandIdAndActiveTrueAndExcludeBrandDiscountTrue(brandId);

        auditLogService.record(adminId, "BRAND_DISCOUNT_APPLY", "brands/" + brandId + "/discount", ip, "SUCCESS",
                "type=" + req.type() + ",value=" + value + ",active=" + req.active());

        return new BrandDtos.BrandDiscountApplyResponse(
                brand.getId(),
                brand.getName(),
                toDiscountInfo(brand, Instant.now()),
                Math.max(0, totalActive - excluded),
                excluded
        );
    }

    @Transactional
    public BrandDtos.BrandDiscountApplyResponse clearBrandDiscount(UUID brandId, UUID adminId, String ip) {
        Brand brand = getBrandEntity(brandId);
        User admin = userRepository.findById(adminId).orElse(null);

        BrandDiscountHistory history = new BrandDiscountHistory();
        history.setBrand(brand);
        history.setChangedBy(admin);
        history.setOldDiscountType(brand.getDiscountType());
        history.setOldDiscountValue(brand.getDiscountValue());
        history.setNewDiscountType(null);
        history.setNewDiscountValue(BigDecimal.ZERO);
        history.setNote("Brand discount cleared");
        historyRepository.save(history);

        brand.setDiscountType(null);
        brand.setDiscountValue(BigDecimal.ZERO);
        brand.setDiscountActive(false);
        brand.setDiscountStartsAt(null);
        brand.setDiscountEndsAt(null);
        brand = brandRepository.save(brand);

        auditLogService.record(adminId, "BRAND_DISCOUNT_CLEAR", "brands/" + brandId + "/discount", ip, "SUCCESS", null);

        long totalActive = productRepository.countByBrandIdAndActiveTrue(brandId);
        long excluded = productRepository.countByBrandIdAndActiveTrueAndExcludeBrandDiscountTrue(brandId);
        return new BrandDtos.BrandDiscountApplyResponse(
                brand.getId(),
                brand.getName(),
                toDiscountInfo(brand, Instant.now()),
                0,
                excluded
        );
    }

    @Transactional(readOnly = true)
    public BrandDtos.BrandDiscountPreviewResponse previewBrandDiscount(UUID brandId, BrandDtos.BrandDiscountRequest req) {
        BigDecimal value = req.value() == null ? BigDecimal.ZERO : req.value();
        DiscountCalculator.validateDiscountRule(req.type(), value, req.active(), req.startsAt(), req.endsAt());
        Brand brand = getBrandEntity(brandId);
        Instant now = Instant.now();

        List<Product> products = productRepository.findByBrandIdAndActiveTrueOrderByNameAsc(brandId);
        List<BrandDtos.BrandDiscountPreviewItem> items = products.stream().map(p -> {
            ProductDtos.PricingSummary current = DiscountCalculator.calculatePricing(p, now);
            ProductDtos.PricingSummary preview = DiscountCalculator.calculatePricingWithBrandRule(
                    p, req.type(), value, req.active(), req.startsAt(), req.endsAt(), now);
            return new BrandDtos.BrandDiscountPreviewItem(
                    p.getId(), p.getBarcode(), p.getName(),
                    current.originalPrice(), current.finalPrice(), preview.finalPrice(),
                    p.isExcludeBrandDiscount()
            );
        }).toList();

        return new BrandDtos.BrandDiscountPreviewResponse(brand.getId(), brand.getName(), items);
    }

    @Transactional(readOnly = true)
    public List<BrandDtos.BrandDiscountHistoryResponse> getDiscountHistory(UUID brandId) {
        getBrandEntity(brandId);
        return historyRepository.findByBrandIdOrderByChangedAtDesc(brandId).stream()
                .map(h -> new BrandDtos.BrandDiscountHistoryResponse(
                        h.getId(),
                        h.getBrand().getId(),
                        h.getChangedBy() == null ? null : h.getChangedBy().getId(),
                        h.getOldDiscountType(),
                        h.getOldDiscountValue(),
                        h.getNewDiscountType(),
                        h.getNewDiscountValue(),
                        h.getStartsAt(),
                        h.getEndsAt(),
                        h.getNote(),
                        h.getChangedAt()
                )).toList();
    }

    @Transactional(readOnly = true)
    public List<BrandDtos.BrandResponse> listActiveBrands() {
        Instant now = Instant.now();
        return brandRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(b -> toResponse(b, now)).toList();
    }

    @Transactional(readOnly = true)
    public List<BrandDtos.BrandResponse> listAllBrands() {
        Instant now = Instant.now();
        return brandRepository.findAllByOrderByNameAsc().stream()
                .map(b -> toResponse(b, now)).toList();
    }

    public Brand getBrandEntity(UUID brandId) {
        return brandRepository.findById(brandId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "BRAND_NOT_FOUND", "Brand not found."));
    }

    public BrandDtos.BrandResponse toResponse(Brand b, Instant now) {
        return new BrandDtos.BrandResponse(
                b.getId(), b.getName(), b.getSlug(), b.getDescription(), b.isActive(),
                toDiscountInfo(b, now),
                productRepository.countByBrandIdAndActiveTrue(b.getId())
        );
    }

    public static BrandDtos.DiscountInfo toDiscountInfo(Brand b, Instant now) {
        boolean effective = DiscountCalculator.isRuleCurrentlyEffective(
                b.getDiscountType(), b.getDiscountValue(), b.isDiscountActive(),
                b.getDiscountStartsAt(), b.getDiscountEndsAt(), now);
        return new BrandDtos.DiscountInfo(
                b.getDiscountType(), b.getDiscountValue(), b.isDiscountActive(),
                effective, b.getDiscountStartsAt(), b.getDiscountEndsAt()
        );
    }
}
