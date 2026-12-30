package com.storesync.warehouse;

import com.storesync.user.UserAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class WarehouseScopeServiceImpl implements WarehouseScopeService {

    private final UserAccessService userAccessService;

    @Override
    @Transactional(readOnly = true)
    public void assertAccess(Long userId, Long warehouseId) {
        if (userId == null || warehouseId == null) {
            throw new AccessDeniedException("Warehouse access denied");
        }
        if (userAccessService.isOwner(userId)) {
            return;
        }
        if (!userAccessService.hasWarehouseAccess(userId, warehouseId)) {
            log.warn("Warehouse scope denied: userId={}, warehouseId={}", userId, warehouseId);
            throw new AccessDeniedException("You do not have access to warehouse " + warehouseId);
        }
    }
}
