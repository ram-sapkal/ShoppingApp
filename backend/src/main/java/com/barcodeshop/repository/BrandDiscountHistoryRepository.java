package com.barcodeshop.repository;

import com.barcodeshop.domain.entity.BrandDiscountHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BrandDiscountHistoryRepository extends JpaRepository<BrandDiscountHistory, UUID> {
    List<BrandDiscountHistory> findByBrandIdOrderByChangedAtDesc(UUID brandId);
}
