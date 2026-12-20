package com.barcodeshop.service;

import com.barcodeshop.domain.entity.Brand;
import com.barcodeshop.domain.entity.Category;
import com.barcodeshop.domain.entity.Product;
import com.barcodeshop.domain.entity.ProductImage;
import com.barcodeshop.dto.ImageDtos;
import com.barcodeshop.dto.PageResponse;
import com.barcodeshop.dto.ProductDtos;
import com.barcodeshop.exception.ApiException;
import com.barcodeshop.repository.ProductImageRepository;
import com.barcodeshop.repository.ProductRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
public class ProductService {

    private static final int MAX_IMAGES_PER_PRODUCT = 10;
    private static final int MAX_PAGE_SIZE = 100;

    private final ProductRepository productRepository;
    private final ProductImageRepository imageRepository;
    private final BrandService brandService;
    private final CategoryService categoryService;
    private final ImageSanitizationService imageSanitizationService;
    private final AuditLogService auditLogService;

    public ProductService(ProductRepository productRepository,
                          ProductImageRepository imageRepository,
                          BrandService brandService,
                          CategoryService categoryService,
                          ImageSanitizationService imageSanitizationService,
                          AuditLogService auditLogService) {
        this.productRepository = productRepository;
        this.imageRepository = imageRepository;
        this.brandService = brandService;
        this.categoryService = categoryService;
        this.imageSanitizationService = imageSanitizationService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public ProductDtos.ProductResponse createProduct(ProductDtos.CreateProductRequest req, UUID adminId, String ip) {
        String barcode = req.barcode().trim();
        if (productRepository.existsByBarcode(barcode)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_BARCODE", "A product with this barcode already exists.");
        }

        Brand brand = brandService.getBrandEntity(req.brandId());
        Category category = categoryService.getCategoryEntity(req.categoryId());

        Product p = new Product();
        p.setBarcode(barcode);
        p.setName(req.name().trim());
        p.setDescription(req.description() == null ? null : req.description().trim());
        p.setBrand(brand);
        p.setCategory(category);
        p.setSize(req.size() == null || req.size().isBlank() ? null : req.size().trim());
        p.setStockQty(req.stockQty());
        p.setPrice(req.price());
        p.setExcludeBrandDiscount(req.excludeBrandDiscount());
        p.setActive(true);
        applyProductDiscount(p, req.discount());

        p = productRepository.save(p);

        if (req.images() != null && !req.images().isEmpty()) {
            boolean primaryAssigned = false;
            int order = 0;
            for (ImageDtos.ImageUploadRequest imgReq : req.images()) {
                boolean isPrimary = imgReq.primary() && !primaryAssigned;
                if (order == 0 && req.images().stream().noneMatch(ImageDtos.ImageUploadRequest::primary)) {
                    isPrimary = true;
                }
                if (isPrimary) {
                    primaryAssigned = true;
                }
                saveSanitizedImage(p, imgReq, isPrimary, imgReq.sortOrder() == null ? order : imgReq.sortOrder());
                order++;
            }
        }

        auditLogService.record(adminId, "PRODUCT_CREATE", "products/" + p.getId(), ip, "SUCCESS", "barcode=" + barcode);
        return toProductResponse(p, true, true, Instant.now());
    }

    @Transactional
    public ProductDtos.ProductResponse updateProduct(UUID id, ProductDtos.UpdateProductRequest req, UUID adminId, String ip) {
        Product p = productRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found."));

        if (req.barcode() != null && !req.barcode().isBlank()) {
            String barcode = req.barcode().trim();
            if (!barcode.equals(p.getBarcode()) && productRepository.existsByBarcode(barcode)) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_BARCODE", "A product with this barcode already exists.");
            }
            p.setBarcode(barcode);
        }
        if (req.name() != null && !req.name().isBlank()) p.setName(req.name().trim());
        if (req.description() != null) p.setDescription(req.description().trim());
        if (req.brandId() != null) p.setBrand(brandService.getBrandEntity(req.brandId()));
        if (req.categoryId() != null) p.setCategory(categoryService.getCategoryEntity(req.categoryId()));
        if (req.size() != null) p.setSize(req.size().isBlank() ? null : req.size().trim());
        if (req.stockQty() != null) p.setStockQty(req.stockQty());
        if (req.price() != null) p.setPrice(req.price());
        if (req.excludeBrandDiscount() != null) p.setExcludeBrandDiscount(req.excludeBrandDiscount());
        if (req.active() != null) p.setActive(req.active());
        if (req.discount() != null) applyProductDiscount(p, req.discount());

        p = productRepository.save(p);
        auditLogService.record(adminId, "PRODUCT_UPDATE", "products/" + id, ip, "SUCCESS", null);
        return toProductResponse(p, true, true, Instant.now());
    }

    @Transactional
    public ProductDtos.ProductResponse adjustStock(UUID id, ProductDtos.StockAdjustRequest req, UUID adminId, String ip) {
        Product p = productRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found."));
        int nextQty = "SET".equals(req.mode()) ? req.qty() : p.getStockQty() + req.qty();
        if (nextQty < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STOCK", "Stock quantity cannot become negative.");
        }
        p.setStockQty(nextQty);
        p = productRepository.save(p);
        auditLogService.record(adminId, "STOCK_ADJUST", "products/" + id, ip, "SUCCESS", req.mode() + ":" + req.qty());
        return toProductResponse(p, false, false, Instant.now());
    }

    @Transactional
    public void deleteProduct(UUID id, boolean hardDelete, UUID adminId, String ip) {
        Product p = productRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found."));
        if (hardDelete) {
            productRepository.delete(p);
        } else {
            p.setActive(false);
            productRepository.save(p);
        }
        auditLogService.record(adminId, "PRODUCT_DELETE", "products/" + id, ip, "SUCCESS", "hard=" + hardDelete);
    }

    @Transactional
    public ImageDtos.ImageResponse addImage(UUID productId, ImageDtos.ImageUploadRequest req, UUID adminId, String ip) {
        Product p = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found."));
        long existingCount = imageRepository.countByProductId(productId);
        if (existingCount >= MAX_IMAGES_PER_PRODUCT) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMAGE_LIMIT_REACHED",
                    "Maximum " + MAX_IMAGES_PER_PRODUCT + " images allowed per product.");
        }
        boolean makePrimary = req.primary() || existingCount == 0;
        if (makePrimary) {
            imageRepository.clearPrimaryForProduct(productId);
        }
        ProductImage img = saveSanitizedImage(p, req, makePrimary, req.sortOrder() == null ? (int) existingCount : req.sortOrder());
        auditLogService.record(adminId, "IMAGE_UPLOAD", "products/" + productId + "/images/" + img.getId(), ip, "SUCCESS",
                img.getMimeType() + "," + img.getFileSizeBytes() + "B");
        return toImageResponse(img);
    }

    @Transactional
    public ImageDtos.ImageResponse updateImage(UUID productId, UUID imageId, ImageDtos.ImageUpdateRequest req, UUID adminId, String ip) {
        ProductImage img = imageRepository.findByIdAndProductId(imageId, productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Image not found."));
        if (Boolean.TRUE.equals(req.primary())) {
            imageRepository.clearPrimaryForProduct(productId);
            img.setPrimary(true);
        }
        if (req.sortOrder() != null) img.setSortOrder(req.sortOrder());
        if (req.altText() != null) img.setAltText(req.altText().trim());
        img = imageRepository.save(img);
        auditLogService.record(adminId, "IMAGE_UPDATE", "products/" + productId + "/images/" + imageId, ip, "SUCCESS", null);
        return toImageResponse(img);
    }

    @Transactional
    public void deleteImage(UUID productId, UUID imageId, UUID adminId, String ip) {
        ProductImage img = imageRepository.findByIdAndProductId(imageId, productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Image not found."));
        boolean wasPrimary = img.isPrimary();
        imageRepository.delete(img);
        if (wasPrimary) {
            List<ProductImage> remaining = imageRepository.findByProductIdOrderBySortOrderAscCreatedAtAsc(productId);
            if (!remaining.isEmpty()) {
                ProductImage nextPrimary = remaining.get(0);
                nextPrimary.setPrimary(true);
                imageRepository.save(nextPrimary);
            }
        }
        auditLogService.record(adminId, "IMAGE_DELETE", "products/" + productId + "/images/" + imageId, ip, "SUCCESS", null);
    }

    @Transactional(readOnly = true)
    public ImageDtos.ImageResponse getImageById(UUID imageId, boolean includeInactiveProduct) {
        ProductImage img = imageRepository.findById(imageId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Image not found."));
        if (!includeInactiveProduct && !img.getProduct().isActive()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Image not found.");
        }
        return toImageResponse(img);
    }

    @Transactional(readOnly = true)
    public ProductDtos.ProductResponse getProductDetail(UUID id, boolean includeInactive) {
        Product p = productRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found."));
        if (!includeInactive && (!p.isActive() || !p.getBrand().isActive() || !p.getCategory().isActive())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found.");
        }
        return toProductResponse(p, true, true, Instant.now());
    }

    @Transactional(readOnly = true)
    public ProductDtos.ProductResponse getByBarcode(String barcode) {
        if (barcode == null || !barcode.matches("^[A-Za-z0-9\\-_]{3,64}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_BARCODE", "Invalid barcode format.");
        }
        Product p = productRepository.findByBarcodeAndActiveTrue(barcode.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "No active product matches this barcode."));
        if (!p.getBrand().isActive() || !p.getCategory().isActive()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "No active product matches this barcode.");
        }
        return toProductResponse(p, true, true, Instant.now());
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductDtos.ProductResponse> searchCatalog(
            String query,
            List<UUID> brandIds,
            UUID categoryId,
            List<String> sizes,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            boolean inStockOnly,
            boolean onSaleOnly,
            String sortKey,
            boolean includeThumbnails,
            boolean includeInactive,
            int page,
            int limit) {

        int safePage = Math.max(1, page);
        int safeLimit = Math.min(MAX_PAGE_SIZE, Math.max(1, limit));
        Instant now = Instant.now();

        Specification<Product> spec = buildSpec(query, brandIds, categoryId, sizes, inStockOnly, includeInactive);

        // If filtering/sorting on dynamically computed final_price or discount, evaluate safely in memory
        boolean requiresDynamicPricingSort = minPrice != null || maxPrice != null || onSaleOnly
                || "price_asc".equals(sortKey) || "price_desc".equals(sortKey) || "discount_desc".equals(sortKey);

        if (!requiresDynamicPricingSort) {
            Pageable pageable = PageRequest.of(safePage - 1, safeLimit, resolveDbSort(sortKey));
            Page<Product> result = productRepository.findAll(spec, pageable);
            List<ProductDtos.ProductResponse> items = result.getContent().stream()
                    .map(p -> toProductResponse(p, includeThumbnails, false, now))
                    .toList();
            return new PageResponse<>(items, new PageResponse.Pagination(
                    safePage, safeLimit, result.getTotalElements(), result.getTotalPages()));
        }

        List<Product> matched = productRepository.findAll(spec);
        List<ProductDtos.ProductResponse> evaluated = matched.stream()
                .map(p -> toProductResponse(p, includeThumbnails, false, now))
                .filter(dto -> !onSaleOnly || dto.pricing().effectiveDiscountAmount().compareTo(BigDecimal.ZERO) > 0)
                .filter(dto -> minPrice == null || dto.pricing().finalPrice().compareTo(minPrice) >= 0)
                .filter(dto -> maxPrice == null || dto.pricing().finalPrice().compareTo(maxPrice) <= 0)
                .sorted(resolveDynamicComparator(sortKey))
                .toList();

        int total = evaluated.size();
        int totalPages = (int) Math.ceil((double) total / safeLimit);
        int fromIdx = Math.min((safePage - 1) * safeLimit, total);
        int toIdx = Math.min(fromIdx + safeLimit, total);
        return new PageResponse<>(evaluated.subList(fromIdx, toIdx),
                new PageResponse.Pagination(safePage, safeLimit, total, totalPages));
    }

    @Transactional(readOnly = true)
    public ProductDtos.FilterFacetsResponse getFilterFacets() {
        Instant now = Instant.now();
        List<Product> activeProducts = productRepository.findByActiveTrue();
        BigDecimal minPrice = activeProducts.stream()
                .map(p -> DiscountCalculator.calculatePricing(p, now).finalPrice())
                .min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal maxPrice = activeProducts.stream()
                .map(p -> DiscountCalculator.calculatePricing(p, now).finalPrice())
                .max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);

        return new ProductDtos.FilterFacetsResponse(
                productRepository.findDistinctActiveSizes(),
                minPrice,
                maxPrice,
                brandService.listActiveBrands(),
                categoryService.listActive()
        );
    }

    private Specification<Product> buildSpec(String query,
                                             List<UUID> brandIds,
                                             UUID categoryId,
                                             List<String> sizes,
                                             boolean inStockOnly,
                                             boolean includeInactive) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!includeInactive) {
                predicates.add(cb.isTrue(root.get("active")));
                predicates.add(cb.isTrue(root.get("brand").get("active")));
                predicates.add(cb.isTrue(root.get("category").get("active")));
            }
            if (query != null && !query.isBlank()) {
                String escaped = escapeLike(query.trim().toLowerCase(Locale.ROOT));
                String pattern = "%" + escaped + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern, '\\'),
                        cb.like(cb.lower(root.get("barcode")), pattern, '\\')
                ));
            }
            if (brandIds != null && !brandIds.isEmpty()) {
                predicates.add(root.get("brand").get("id").in(brandIds));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (sizes != null && !sizes.isEmpty()) {
                predicates.add(root.get("size").in(sizes));
            }
            if (inStockOnly) {
                predicates.add(cb.greaterThan(root.get("stockQty"), 0));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static String escapeLike(String input) {
        return input.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static Sort resolveDbSort(String sortKey) {
        if ("name_asc".equals(sortKey)) {
            return Sort.by(Sort.Direction.ASC, "name");
        }
        return Sort.by(Sort.Direction.DESC, "createdAt");
    }

    private static Comparator<ProductDtos.ProductResponse> resolveDynamicComparator(String sortKey) {
        if ("price_asc".equals(sortKey)) {
            return Comparator.comparing(dto -> dto.pricing().finalPrice());
        }
        if ("price_desc".equals(sortKey)) {
            return Comparator.comparing((ProductDtos.ProductResponse dto) -> dto.pricing().finalPrice()).reversed();
        }
        if ("discount_desc".equals(sortKey)) {
            return Comparator.comparing((ProductDtos.ProductResponse dto) -> dto.pricing().effectiveDiscountPercent()).reversed();
        }
        return Comparator.comparing(ProductDtos.ProductResponse::createdAt).reversed();
    }

    private void applyProductDiscount(Product p, ProductDtos.DiscountInput discount) {
        if (discount == null) {
            return;
        }
        BigDecimal value = discount.value() == null ? BigDecimal.ZERO : discount.value();
        DiscountCalculator.validateDiscountRule(discount.type(), value, discount.active(), discount.startsAt(), discount.endsAt());
        p.setDiscountType(discount.type());
        p.setDiscountValue(value);
        p.setDiscountActive(discount.active());
        p.setDiscountStartsAt(discount.startsAt());
        p.setDiscountEndsAt(discount.endsAt());
    }

    private ProductImage saveSanitizedImage(Product product, ImageDtos.ImageUploadRequest req, boolean primary, int sortOrder) {
        ImageSanitizationService.SanitizedImage clean = imageSanitizationService.sanitize(req.imageBase64());
        ProductImage img = new ProductImage();
        img.setProduct(product);
        img.setMimeType(clean.mimeType());
        img.setFileSizeBytes(clean.fileSizeBytes());
        img.setImageBase64(clean.imageBase64());
        img.setThumbnailBase64(clean.thumbnailBase64());
        img.setPrimary(primary);
        img.setSortOrder(Math.max(0, sortOrder));
        img.setAltText(req.altText() == null ? null : req.altText().trim());
        return imageRepository.save(img);
    }

    private ProductDtos.ProductResponse toProductResponse(Product p, boolean includeThumbnails, boolean includeAllImages, Instant now) {
        ProductDtos.PricingSummary pricing = DiscountCalculator.calculatePricing(p, now);

        ImageDtos.PrimaryImageSummary primaryImg = imageRepository.findByProductIdAndPrimaryTrue(p.getId())
                .map(img -> new ImageDtos.PrimaryImageSummary(
                        img.getId(),
                        img.getMimeType(),
                        includeThumbnails ? img.getThumbnailBase64() : null
                )).orElse(null);

        List<ImageDtos.ImageResponse> fullImages = includeAllImages
                ? imageRepository.findByProductIdOrderBySortOrderAscCreatedAtAsc(p.getId()).stream()
                    .map(this::toImageResponse).toList()
                : null;

        ProductDtos.DiscountInput productDiscount = new ProductDtos.DiscountInput(
                p.getDiscountType(), p.getDiscountValue(), p.isDiscountActive(),
                p.getDiscountStartsAt(), p.getDiscountEndsAt()
        );

        return new ProductDtos.ProductResponse(
                p.getId(),
                p.getBarcode(),
                p.getName(),
                p.getDescription(),
                new ProductDtos.BrandRef(p.getBrand().getId(), p.getBrand().getName(), p.getBrand().getSlug()),
                new ProductDtos.CategoryRef(p.getCategory().getId(), p.getCategory().getName(), p.getCategory().getSlug()),
                p.getSize(),
                p.getStockQty(),
                DiscountCalculator.toStockStatus(p.getStockQty()),
                p.isExcludeBrandDiscount(),
                p.isActive(),
                productDiscount,
                pricing,
                primaryImg,
                fullImages,
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }

    private ImageDtos.ImageResponse toImageResponse(ProductImage img) {
        return new ImageDtos.ImageResponse(
                img.getId(),
                img.getProduct().getId(),
                img.getMimeType(),
                img.getFileSizeBytes(),
                img.isPrimary(),
                img.getSortOrder(),
                img.getAltText(),
                img.getImageBase64(),
                img.getThumbnailBase64()
        );
    }
}
