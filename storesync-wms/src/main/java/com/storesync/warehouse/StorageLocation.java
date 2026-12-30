package com.storesync.warehouse;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "storage_locations")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StorageLocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(nullable = false, length = 30)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LocationType type = LocationType.STORAGE;

    @Column(length = 20)
    private String zone;

    @Column(name = "row_no", length = 20)
    private String rowNo;

    @Column(length = 20)
    private String shelf;

    @Column(length = 20)
    private String bin;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    public StorageLocation(
            Long warehouseId,
            String code,
            LocationType type,
            String zone,
            String rowNo,
            String shelf,
            String bin
    ) {
        this.warehouseId = warehouseId;
        this.code = code;
        this.type = type;
        this.zone = zone;
        this.rowNo = rowNo;
        this.shelf = shelf;
        this.bin = bin;
        this.active = true;
    }
}
