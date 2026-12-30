package com.storesync.product;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "reorder_levels")
@IdClass(ReorderLevelId.class)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReorderLevel {

    @Id
    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Id
    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(nullable = false)
    private int level;

    public ReorderLevel(Long productId, Long warehouseId, int level) {
        this.productId = productId;
        this.warehouseId = warehouseId;
        this.level = level;
    }
}
