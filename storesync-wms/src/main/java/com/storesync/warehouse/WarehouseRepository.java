package com.storesync.warehouse;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {

    Optional<Warehouse> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    List<Warehouse> findAllByOrderByNameAsc();

    List<Warehouse> findAllByActiveTrueOrderByNameAsc();

    @Query("SELECT w.id FROM Warehouse w WHERE LOWER(w.city) = LOWER(:city) AND w.active = true ORDER BY w.id ASC")
    List<Long> findActiveIdsByCityIgnoreCase(@Param("city") String city);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Warehouse w WHERE w.id IN :ids ORDER BY w.id ASC")
    List<Warehouse> findAllByIdInOrderByIdAscForUpdate(@Param("ids") Collection<Long> ids);
}
