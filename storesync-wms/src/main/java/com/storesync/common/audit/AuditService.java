package com.storesync.common.audit;

public interface AuditService {

    void log(Long userId, String action, String entity, Long entityId, String details);

    void log(Long userId, String action, String entity, Long entityId, Long warehouseId, String details);

    void logIndependentFailure(Long userId, String action, String entity, Long entityId, String details);
}
