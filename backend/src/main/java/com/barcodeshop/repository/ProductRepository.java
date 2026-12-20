package com.barcodeshop.repository;

import com.barcodeshop.domain.entity.Product;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID>, JpaSpecificationExecutor<Product> {

    boolean existsByBarcode(String barcode);

    @EntityGraph(attributePaths = {"brand", "category"})
    Optional<Product> findWithDetailsById(UUID id);

    @EntityGraph(attributePaths = {"brand", "category"})
    Optional<Product> findByBarcodeAndActiveTrue(String barcode);

    long countByBrandIdAndActiveTrue(UUID brandId);

    long countByBrandIdAndActiveTrueAndExcludeBrandDiscountTrue(UUID brandId);

    long countByCategoryIdAndActiveTrue(UUID categoryId);

    long countByActiveTrue();

    long countByActiveTrueAndStockQty(int stockQty);

    @Query("SELECT COUNT(p) FROM Product p WHERE p.active = true AND p.stockQty > 0 AND p.stockQty <= :threshold")
    long countLowStock(@Param("threshold") int threshold);

    @EntityGraph(attributePaths = {"brand", "category"})
    List<Product> findByBrandIdAndActiveTrueOrderByNameAsc(UUID brandId);

    @Query("SELECT DISTINCT p.size FROM Product p WHERE p.active = true AND p.size IS NOT NULL ORDER BY p.size ASC")
    List<String> findDistinctActiveSizes();

    @EntityGraph(attributePaths = {"brand", "category"})
    List<Product> findByActiveTrue();
}
