package com.barcodeshop.controller;

import com.barcodeshop.dto.*;
import com.barcodeshop.domain.enums.Role;
import com.barcodeshop.security.jwt.AuthUserPrincipal;
import com.barcodeshop.service.BrandService;
import com.barcodeshop.service.CategoryService;
import com.barcodeshop.service.ProductService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('ADMIN', 'CLIENT')")
public class CatalogController {

    private final ProductService productService;
    private final BrandService brandService;
    private final CategoryService categoryService;

    public CatalogController(ProductService productService,
                             BrandService brandService,
                             CategoryService categoryService) {
        this.productService = productService;
        this.brandService = brandService;
        this.categoryService = categoryService;
    }

    @GetMapping("/catalog/products")
    public ResponseEntity<PageResponse<ProductDtos.ProductResponse>> listProducts(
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

        List<UUID> brandIds = parseUuids(brandIdParam);
        List<String> sizes = parseCsv(sizeParam);
        return ResponseEntity.ok(productService.searchCatalog(
                q, brandIds, categoryId, sizes, minPrice, maxPrice,
                inStock, onSale, sort, includeThumbnails, false, page, limit));
    }

    @GetMapping("/catalog/products/{id}")
    public ResponseEntity<ProductDtos.ProductResponse> getProduct(@PathVariable UUID id) {
        return ResponseEntity.ok(productService.getProductDetail(id, false));
    }

    @GetMapping("/catalog/products/barcode/{barcode}")
    public ResponseEntity<ProductDtos.ProductResponse> getByBarcode(@PathVariable String barcode) {
        return ResponseEntity.ok(productService.getByBarcode(barcode));
    }

    @GetMapping("/catalog/brands")
    public ResponseEntity<List<BrandDtos.BrandResponse>> listBrands() {
        return ResponseEntity.ok(brandService.listActiveBrands());
    }

    @GetMapping("/catalog/categories")
    public ResponseEntity<List<CategoryDtos.CategoryResponse>> listCategories() {
        return ResponseEntity.ok(categoryService.listActive());
    }

    @GetMapping("/catalog/filters")
    public ResponseEntity<ProductDtos.FilterFacetsResponse> getFilters() {
        return ResponseEntity.ok(productService.getFilterFacets());
    }

    @GetMapping("/images/{imageId}")
    public ResponseEntity<ImageDtos.ImageResponse> getImage(@PathVariable UUID imageId,
                                                            @AuthenticationPrincipal AuthUserPrincipal principal) {
        boolean isAdmin = principal != null && principal.role() == Role.ADMIN;
        return ResponseEntity.ok(productService.getImageById(imageId, isAdmin));
    }

    static List<UUID> parseUuids(String csv) {
        if (csv == null || csv.isBlank()) return Collections.emptyList();
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(UUID::fromString)
                .toList();
    }

    static List<String> parseCsv(String csv) {
        if (csv == null || csv.isBlank()) return Collections.emptyList();
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
