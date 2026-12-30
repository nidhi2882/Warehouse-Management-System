package com.storesync.product;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "supplier_products")
@IdClass(SupplierProductId.class)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplierProduct {

    @Id
    @Column(name = "supplier_id", nullable = false)
    private Long supplierId;

    @Id
    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "supplier_price", precision = 12, scale = 2)
    private BigDecimal supplierPrice;

    public SupplierProduct(Long supplierId, Long productId, BigDecimal supplierPrice) {
        this.supplierId = supplierId;
        this.productId = productId;
        this.supplierPrice = supplierPrice;
    }
}
