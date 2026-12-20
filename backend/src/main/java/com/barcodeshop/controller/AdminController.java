package com.barcodeshop.controller;

import com.barcodeshop.dto.*;
import com.barcodeshop.security.jwt.AuthUserPrincipal;
import com.barcodeshop.service.BrandService;
import com.barcodeshop.service.CategoryService;
import com.barcodeshop.service.DashboardService;
import com.barcodeshop.service.ProductService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final ProductService productService;
    private final BrandService brandService;
    private final CategoryService categoryService;
    private final DashboardService dashboardService;

    public AdminController(ProductService productService,
                           BrandService brandService,
                           CategoryService categoryService,
                           DashboardService dashboardService) {
        this.productService = productService;
        this.brandService = brandService;
        this.categoryService = categoryService;
        this.dashboardService = dashboardService;
    }

    // ==================== Products ====================

    @PostMapping("/products")
    public ResponseEntity<ProductDtos.ProductResponse> createProduct(
            @Valid @RequestBody ProductDtos.CreateProductRequest req,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.createProduct(req, admin.userId(), httpReq.getRemoteAddr()));
    }

    @GetMapping("/products")
    public ResponseEntity<PageResponse<ProductDtos.ProductResponse>> listAllProducts(
            @RequestParam(required = false) String q,
            @RequestParam(name = "brand_id", required = false) String brandIdParam,
            @RequestParam(name = "category_id", required = false) UUID categoryId,
            @RequestParam(name = "size", required = false) String sizeParam,
            @RequestParam(name = "min_price", required = false) BigDecimal minPrice,
            @RequestParam(name = "max_price", required = false) BigDecimal maxPrice,
            @RequestParam(name = "in_stock", defaultValue = "false") boolean inStock,
            @RequestParam(name = "on_sale", defaultValue = "false") boolean onSale,
            @RequestParam(name = "sort", defaultValue = "newest") String sort,
            @RequestParam(name = "include_thumbnails", defaultValue = "false") boolean includeThumbnails,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return ResponseEntity.ok(productService.searchCatalog(
                q, CatalogController.parseUuids(brandIdParam), categoryId,
                CatalogController.parseCsv(sizeParam), minPrice, maxPrice,
                inStock, onSale, sort, includeThumbnails, true, page, limit));
    }

    @GetMapping("/products/{id}")
    public ResponseEntity<ProductDtos.ProductResponse> getProduct(@PathVariable UUID id) {
        return ResponseEntity.ok(productService.getProductDetail(id, true));
    }

    @PatchMapping("/products/{id}")
    public ResponseEntity<ProductDtos.ProductResponse> updateProduct(
            @PathVariable UUID id,
            @Valid @RequestBody ProductDtos.UpdateProductRequest req,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(productService.updateProduct(id, req, admin.userId(), httpReq.getRemoteAddr()));
    }

    @PatchMapping("/products/{id}/stock")
    public ResponseEntity<ProductDtos.ProductResponse> adjustStock(
            @PathVariable UUID id,
            @Valid @RequestBody ProductDtos.StockAdjustRequest req,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(productService.adjustStock(id, req, admin.userId(), httpReq.getRemoteAddr()));
    }

    @DeleteMapping("/products/{id}")
    public ResponseEntity<Map<String, Object>> deleteProduct(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean hard,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        productService.deleteProduct(id, hard, admin.userId(), httpReq.getRemoteAddr());
        return ResponseEntity.ok(Map.of("deleted", true, "id", id));
    }

    // ==================== Product Images (Base64) ====================

    @PostMapping("/products/{id}/images")
    public ResponseEntity<ImageDtos.ImageResponse> uploadImage(
            @PathVariable UUID id,
            @Valid @RequestBody ImageDtos.ImageUploadRequest req,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.addImage(id, req, admin.userId(), httpReq.getRemoteAddr()));
    }

    @PatchMapping("/products/{id}/images/{imageId}")
    public ResponseEntity<ImageDtos.ImageResponse> updateImage(
            @PathVariable UUID id,
            @PathVariable UUID imageId,
            @Valid @RequestBody ImageDtos.ImageUpdateRequest req,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(productService.updateImage(id, imageId, req, admin.userId(), httpReq.getRemoteAddr()));
    }

    @DeleteMapping("/products/{id}/images/{imageId}")
    public ResponseEntity<Map<String, Object>> deleteImage(
            @PathVariable UUID id,
            @PathVariable UUID imageId,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        productService.deleteImage(id, imageId, admin.userId(), httpReq.getRemoteAddr());
        return ResponseEntity.ok(Map.of("deleted", true, "imageId", imageId));
    }

    // ==================== Brands & Brand-Level Discounts ====================

    @PostMapping("/brands")
    public ResponseEntity<BrandDtos.BrandResponse> createBrand(
            @Valid @RequestBody BrandDtos.CreateBrandRequest req,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(brandService.createBrand(req, admin.userId(), httpReq.getRemoteAddr()));
    }

    @GetMapping("/brands")
    public ResponseEntity<List<BrandDtos.BrandResponse>> listBrands() {
        return ResponseEntity.ok(brandService.listAllBrands());
    }

    @PatchMapping("/brands/{id}")
    public ResponseEntity<BrandDtos.BrandResponse> updateBrand(
            @PathVariable UUID id,
            @Valid @RequestBody BrandDtos.UpdateBrandRequest req,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(brandService.updateBrand(id, req, admin.userId(), httpReq.getRemoteAddr()));
    }

    @PutMapping("/brands/{id}/discount")
    public ResponseEntity<BrandDtos.BrandDiscountApplyResponse> applyBrandDiscount(
            @PathVariable UUID id,
            @Valid @RequestBody BrandDtos.BrandDiscountRequest req,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(brandService.applyBrandDiscount(id, req, admin.userId(), httpReq.getRemoteAddr()));
    }

    @DeleteMapping("/brands/{id}/discount")
    public ResponseEntity<BrandDtos.BrandDiscountApplyResponse> clearBrandDiscount(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(brandService.clearBrandDiscount(id, admin.userId(), httpReq.getRemoteAddr()));
    }

    @PostMapping("/brands/{id}/discount/preview")
    public ResponseEntity<BrandDtos.BrandDiscountPreviewResponse> previewBrandDiscount(
            @PathVariable UUID id,
            @Valid @RequestBody BrandDtos.BrandDiscountRequest req) {
        return ResponseEntity.ok(brandService.previewBrandDiscount(id, req));
    }

    @GetMapping("/brands/{id}/discount/history")
    public ResponseEntity<List<BrandDtos.BrandDiscountHistoryResponse>> getBrandDiscountHistory(@PathVariable UUID id) {
        return ResponseEntity.ok(brandService.getDiscountHistory(id));
    }

    // ==================== Categories ====================

    @PostMapping("/categories")
    public ResponseEntity<CategoryDtos.CategoryResponse> createCategory(
            @Valid @RequestBody CategoryDtos.CreateCategoryRequest req,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(categoryService.create(req, admin.userId(), httpReq.getRemoteAddr()));
    }

    @GetMapping("/categories")
    public ResponseEntity<List<CategoryDtos.CategoryResponse>> listCategories() {
        return ResponseEntity.ok(categoryService.listAll());
    }

    @PatchMapping("/categories/{id}")
    public ResponseEntity<CategoryDtos.CategoryResponse> updateCategory(
            @PathVariable UUID id,
            @Valid @RequestBody CategoryDtos.UpdateCategoryRequest req,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(categoryService.update(id, req, admin.userId(), httpReq.getRemoteAddr()));
    }

    @DeleteMapping("/categories/{id}")
    public ResponseEntity<Map<String, Object>> deleteCategory(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthUserPrincipal admin,
            HttpServletRequest httpReq) {
        categoryService.delete(id, admin.userId(), httpReq.getRemoteAddr());
        return ResponseEntity.ok(Map.of("deleted", true, "id", id));
    }

    // ==================== Dashboard ====================

    @GetMapping("/dashboard/summary")
    public ResponseEntity<ProductDtos.DashboardSummaryResponse> dashboardSummary() {
        return ResponseEntity.ok(dashboardService.getSummary());
    }
}
