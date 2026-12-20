package com.barcodeshop.domain.entity;

import com.barcodeshop.domain.enums.DiscountType;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "brand_discount_history")
public class BrandDiscountHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "brand_id", nullable = false)
    private Brand brand;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by")
    private User changedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "old_discount_type")
    private DiscountType oldDiscountType;

    @Column(name = "old_discount_value", precision = 12, scale = 2)
    private BigDecimal oldDiscountValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_discount_type")
    private DiscountType newDiscountType;

    @Column(name = "new_discount_value", precision = 12, scale = 2)
    private BigDecimal newDiscountValue;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column
    private String note;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    @PrePersist
    void onCreate() {
        this.changedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Brand getBrand() { return brand; }
    public void setBrand(Brand brand) { this.brand = brand; }
    public User getChangedBy() { return changedBy; }
    public void setChangedBy(User changedBy) { this.changedBy = changedBy; }
    public DiscountType getOldDiscountType() { return oldDiscountType; }
    public void setOldDiscountType(DiscountType oldDiscountType) { this.oldDiscountType = oldDiscountType; }
    public BigDecimal getOldDiscountValue() { return oldDiscountValue; }
    public void setOldDiscountValue(BigDecimal oldDiscountValue) { this.oldDiscountValue = oldDiscountValue; }
    public DiscountType getNewDiscountType() { return newDiscountType; }
    public void setNewDiscountType(DiscountType newDiscountType) { this.newDiscountType = newDiscountType; }
    public BigDecimal getNewDiscountValue() { return newDiscountValue; }
    public void setNewDiscountValue(BigDecimal newDiscountValue) { this.newDiscountValue = newDiscountValue; }
    public Instant getStartsAt() { return startsAt; }
    public void setStartsAt(Instant startsAt) { this.startsAt = startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public void setEndsAt(Instant endsAt) { this.endsAt = endsAt; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public Instant getChangedAt() { return changedAt; }
}
