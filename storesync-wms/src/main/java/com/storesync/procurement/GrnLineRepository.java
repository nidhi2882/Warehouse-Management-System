package com.storesync.procurement;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GrnLineRepository extends JpaRepository<GrnLine, Long> {

    List<GrnLine> findByGrnIdOrderByIdAsc(Long grnId);

    void deleteByGrnId(Long grnId);
}
