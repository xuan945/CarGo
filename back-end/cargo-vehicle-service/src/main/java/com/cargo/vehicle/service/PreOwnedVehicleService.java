package com.cargo.vehicle.service;

import com.cargo.vehicle.dto.*;
import com.cargo.vehicle.entity.PreOwnedVehicle;
import com.cargo.vehicle.token.CurrentUser;

import java.util.List;
import java.util.Map;

/**
 * 二手车车源业务接口，处理草稿与内嵌检测报告覆盖
 */
public interface PreOwnedVehicleService {
    VehiclePageResponse<Map<String, Object>> listManaged(CurrentUser user, Long organizationId, String status,
                                                          int page, int pageSize, String requestId,
                                                          String clientIp, String userAgent);

    Map<String, Object> detailManaged(CurrentUser user, long id, String requestId, String clientIp, String userAgent);

    PreOwnedVehicle createManaged(CurrentUser user, CreatePreOwnedVehicleRequest request, String requestId);

    PreOwnedVehicle updateManaged(CurrentUser user, long id, UpdatePreOwnedVehicleRequest request, String requestId);

    PreOwnedVehicle replaceReportManaged(CurrentUser user, long id, String requestId, UpdateInspectionReportRequest request);

    PreOwnedVehicle publishManaged(CurrentUser user, long id, long version, String requestId);

    PreOwnedVehicle unpublishManaged(CurrentUser user, long id, long version, String requestId);

    void deleteDraftManaged(CurrentUser user, long id, long version, String requestId);

    PreOwnedVehicle create(long tenantId, CreatePreOwnedVehicleRequest request);

    PreOwnedVehicle get(long tenantId, long id);
    PreOwnedVehicleDetailResponse managementDetail(long tenantId, long id);

    PublicPreOwnedVehicleResponse getPublished(long id);

    PreOwnedVehicle update(long tenantId, long id, UpdatePreOwnedVehicleRequest request);

    PreOwnedVehicle replaceReport(long tenantId, long actorUserId, long id, String requestId, UpdateInspectionReportRequest request);

    PreOwnedVehicle publish(long tenantId, long id, long version);

    PreOwnedVehicle unpublish(long tenantId, long id, long version);

    void deleteDraft(long tenantId, long id, long version);

    VehiclePageResponse<PublicPreOwnedVehicleResponse> listPublished(String brand, int page, int pageSize);

    VehiclePageResponse<PreOwnedVehicle> listByOrganizations(long tenantId, List<Long> organizationIds, String status, int page, int pageSize);
}
