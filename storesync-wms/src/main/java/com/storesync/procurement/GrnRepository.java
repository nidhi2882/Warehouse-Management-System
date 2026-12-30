package com.storesync.procurement;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GrnRepository extends JpaRepository<Grn, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM Grn g WHERE g.id = :id")
    Optional<Grn> findForUpdateById(@Param("id") Long id);

    @Query("""
            SELECT g FROM Grn g
            WHERE (:warehouseIds IS NULL OR g.warehouseId IN :warehouseIds)
              AND (:warehouseId IS NULL OR g.warehouseId = :warehouseId)
              AND (:poId IS NULL OR g.poId = :poId)
              AND (:status IS NULL OR g.status = :status)
            ORDER BY g.createdAt DESC, g.id DESC
            """)
    Page<Grn> search(
            @Param("warehouseIds") Collection<Long> warehouseIds,
            @Param("warehouseId") Long warehouseId,
            @Param("poId") Long poId,
            @Param("status") GrnStatus status,
            Pageable pageable
    );

    List<Grn> findByPoIdOrderByCreatedAtDescIdDesc(Long poId);

    boolean existsByPoIdAndStatus(Long poId, GrnStatus status);
}
