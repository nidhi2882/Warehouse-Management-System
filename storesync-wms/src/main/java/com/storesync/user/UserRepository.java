package com.storesync.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    @Query("SELECT u FROM User u LEFT JOIN FETCH u.warehouses WHERE LOWER(u.email) = LOWER(:email)")
    Optional<User> findWithWarehousesByEmailIgnoreCase(@Param("email") String email);

    @Query("SELECT u FROM User u LEFT JOIN FETCH u.warehouses WHERE u.id = :id")
    Optional<User> findWithWarehousesById(@Param("id") Long id);

    @Query("SELECT DISTINCT u FROM User u LEFT JOIN FETCH u.warehouses ORDER BY u.name ASC")
    List<User> findAllByOrderByNameAsc();

    @Query("""
            SELECT u FROM User u
            JOIN u.warehouses w
            WHERE u.role = 'WORKER'
              AND u.active = true
              AND w.id = :warehouseId
            ORDER BY u.name ASC
            """)
    Page<User> findActiveWorkersByWarehouse(@Param("warehouseId") Long warehouseId, Pageable pageable);

    @Query("""
            SELECT DISTINCT w.code FROM User u
            JOIN u.warehouses w
            WHERE u.role = 'WAREHOUSE_MANAGER'
              AND u.active = true
              AND w.id IN :warehouseIds
              AND (:excludeUserId IS NULL OR u.id <> :excludeUserId)
            """)
    List<String> findWarehouseCodesWithOtherActiveManager(
            @Param("warehouseIds") Collection<Long> warehouseIds,
            @Param("excludeUserId") Long excludeUserId
    );

    long countByRoleAndActiveTrue(Role role);

    boolean existsByRole(Role role);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    boolean existsByIdAndWarehouses_Id(Long userId, Long warehouseId);

    @Query("""
            SELECT u.id FROM User u
            JOIN u.warehouses w
            WHERE u.role = :role
              AND u.active = true
              AND w.id = :warehouseId
            ORDER BY u.id ASC
            """)
    List<Long> findActiveUserIdsByRoleAndWarehouse(
            @Param("role") Role role,
            @Param("warehouseId") Long warehouseId
    );
}
