package com.storesync.procurement;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface DamageReportRepository extends JpaRepository<DamageReport, Long> {

    List<DamageReport> findByGrnLineIdOrderByIdAsc(Long grnLineId);

    List<DamageReport> findByGrnLineIdInOrderByIdAsc(Collection<Long> grnLineIds);
}
