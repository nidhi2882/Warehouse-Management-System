package com.storesync.inventory;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InventoryStockCheckServiceImpl implements InventoryStockCheckService {

    private final InventoryRepository inventoryRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean hasStockAtLocation(Long locationId) {
        return inventoryRepository.existsByLocationIdAndOnHandGreaterThan(locationId, 0);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasStockInWarehouse(Long warehouseId) {
        return inventoryRepository.existsByWarehouseIdAndOnHandGreaterThan(warehouseId, 0);
    }
}
