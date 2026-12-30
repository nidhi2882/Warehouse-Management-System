package com.storesync.order;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "sales_orders")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SalesOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_number", nullable = false, unique = true, length = 30)
    private String orderNumber;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "origin_warehouse_id", nullable = false)
    private Long originWarehouseId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private SalesOrderStatus status = SalesOrderStatus.NEW;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "shipping_address", length = 255)
    private String shippingAddress;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public SalesOrder(
            String orderNumber,
            Long customerId,
            Long originWarehouseId,
            BigDecimal totalAmount,
            String shippingAddress,
            Long createdBy
    ) {
        this.orderNumber = orderNumber;
        this.customerId = customerId;
        this.originWarehouseId = originWarehouseId;
        this.status = SalesOrderStatus.NEW;
        this.totalAmount = totalAmount != null ? totalAmount : BigDecimal.ZERO;
        this.shippingAddress = shippingAddress;
        this.createdBy = createdBy;
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }
}
