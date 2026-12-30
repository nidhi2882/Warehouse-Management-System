package com.storesync.product;

import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.product.dto.ReorderLevelResponse;
import com.storesync.warehouse.WarehouseScopeService;
import com.storesync.warehouse.WarehouseService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ReorderLevelServiceImpl implements ReorderLevelService {

    private final ReorderLevelRepository reorderLevelRepository;
    private final ProductRepository productRepository;
    private final WarehouseService warehouseService;
    private final WarehouseScopeService warehouseScopeService;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public List<ReorderLevelResponse> listByWarehouse(Long warehouseId, Long actorUserId) {
        warehouseScopeService.assertAccess(actorUserId, warehouseId);
        warehouseService.assertWarehouseExists(warehouseId);

        List<ReorderLevel> levels = reorderLevelRepository.findByWarehouseIdOrderByProductIdAsc(warehouseId);
        Map<Long, Product> productsById = new HashMap<>();
        for (Product product : productRepository.findAllById(
                levels.stream().map(ReorderLevel::getProductId).toList())) {
            productsById.put(product.getId(), product);
        }

        List<ReorderLevelResponse> result = new ArrayList<>();
        for (ReorderLevel rl : levels) {
            Product product = productsById.get(rl.getProductId());
            if (product != null) {
                result.add(new ReorderLevelResponse(
                        product.getId(),
                        product.getSku(),
                        product.getName(),
                        rl.getWarehouseId(),
                        rl.getLevel()
                ));
            }
        }
        return result;
    }

    @Override
    @Transactional
    public ReorderLevelResponse upsert(Long warehouseId, Long productId, int level, Long actorUserId) {
        warehouseScopeService.assertAccess(actorUserId, warehouseId);
        warehouseService.assertWarehouseExists(warehouseId);

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", productId));

        ReorderLevelId id = new ReorderLevelId(productId, warehouseId);
        ReorderLevel entity = reorderLevelRepository.findById(id)
                .orElseGet(() -> new ReorderLevel(productId, warehouseId, level));
        entity.setLevel(level);
        ReorderLevel saved = reorderLevelRepository.save(entity);

        auditService.log(actorUserId, "SET_REORDER_LEVEL", "REORDER_LEVEL", productId, warehouseId,
                "level=" + level);

        return new ReorderLevelResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                saved.getWarehouseId(),
                saved.getLevel()
        );
    }
}
