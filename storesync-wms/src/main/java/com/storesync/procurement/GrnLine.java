package com.storesync.procurement;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "grn_lines")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GrnLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "grn_id", nullable = false)
    private Long grnId;

    @Column(name = "po_item_id", nullable = false)
    private Long poItemId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "received_qty", nullable = false)
    private int receivedQty;

    @Column(name = "accepted_qty", nullable = false)
    private int acceptedQty;

    @Column(name = "damaged_qty", nullable = false)
    private int damagedQty = 0;

    public GrnLine(Long grnId, Long poItemId, Long productId, int receivedQty, int acceptedQty, int damagedQty) {
        this.grnId = grnId;
        this.poItemId = poItemId;
        this.productId = productId;
        this.receivedQty = receivedQty;
        this.acceptedQty = acceptedQty;
        this.damagedQty = damagedQty;
    }
}
