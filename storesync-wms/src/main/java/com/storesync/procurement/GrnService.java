package com.storesync.procurement;

import com.storesync.common.api.PagedResponse;
import com.storesync.procurement.dto.DamageReportRequest;
import com.storesync.procurement.dto.DamageReportResponse;
import com.storesync.procurement.dto.GrnRequest;
import com.storesync.procurement.dto.GrnResponse;

import java.util.List;

public interface GrnService {

    GrnResponse create(Long poId, GrnRequest request, Long actorUserId);

    GrnResponse update(Long grnId, GrnRequest request, Long actorUserId);

    GrnResponse cancel(Long grnId, Long actorUserId);

    PagedResponse<GrnResponse> list(
            Long warehouseId,
            Long poId,
            GrnStatus status,
            Integer page,
            Integer size,
            Long actorUserId
    );

    GrnResponse getById(Long grnId, Long actorUserId);

    DamageReportResponse addDamageReport(Long grnLineId, DamageReportRequest request, Long actorUserId);

    List<DamageReportResponse> listDamageReports(Long grnLineId, Long actorUserId);

    // ---- Hand-written state-transition method (TODO: implement before wiring POST /confirm) ----

    GrnResponse confirm(Long grnId, Long actorUserId);
}
