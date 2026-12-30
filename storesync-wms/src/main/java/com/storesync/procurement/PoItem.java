package com.storesync.procurement;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "po_items")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PoItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "po_id", nullable = false)
    private Long poId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "ordered_qty", nullable = false)
    private int orderedQty;

    @Column(name = "received_qty", nullable = false)
    private int receivedQty = 0;

    @Column(name = "unit_cost", precision = 12, scale = 2)
    private BigDecimal unitCost;

    public PoItem(Long poId, Long productId, int orderedQty, BigDecimal unitCost) {
        this.poId = poId;
        this.productId = productId;
        this.orderedQty = orderedQty;
        this.receivedQty = 0;
        this.unitCost = unitCost;
    }
}
