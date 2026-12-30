package com.storesync.common.audit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditServiceImpl implements AuditService {

    private final AuditLogRepository auditLogRepository;

    @Override
    @Transactional
    public void log(Long userId, String action, String entity, Long entityId, String details) {
        log(userId, action, entity, entityId, null, details);
    }

    @Override
    @Transactional
    public void log(Long userId, String action, String entity, Long entityId, Long warehouseId, String details) {
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        AuditLog entry = new AuditLog(userId, action, entity, entityId, warehouseId, correlationId, details);
        auditLogRepository.save(entry);
        log.info("Audit recorded: userId={}, action={}, entity={}, entityId={}, warehouseId={}",
                userId, action, entity, entityId, warehouseId);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logIndependentFailure(Long userId, String action, String entity, Long entityId, String details) {
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        AuditLog entry = new AuditLog(userId, action, entity, entityId, null, correlationId, details);
        auditLogRepository.save(entry);
        log.warn("Audit failure recorded: userId={}, action={}, entity={}", userId, action, entity);
    }
}
