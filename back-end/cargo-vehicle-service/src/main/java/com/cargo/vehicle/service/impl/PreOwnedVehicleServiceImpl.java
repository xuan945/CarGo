package com.cargo.vehicle.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.vehicle.client.OrganizationScopeClient;
import com.cargo.vehicle.dto.CreatePreOwnedVehicleRequest;
import com.cargo.vehicle.dto.UpdateInspectionReportRequest;
import com.cargo.vehicle.dto.UpdatePreOwnedVehicleRequest;
import com.cargo.vehicle.dto.VehiclePageResponse;
import com.cargo.vehicle.dto.PublicPreOwnedVehicleResponse;
import com.cargo.vehicle.dto.PreOwnedVehicleDetailResponse;
import com.cargo.vehicle.entity.PreOwnedVehicle;
import com.cargo.vehicle.repository.PreOwnedVehicleRepository;
import com.cargo.vehicle.repository.VehicleAuditRepository;
import com.cargo.vehicle.service.PreOwnedVehicleService;
import com.cargo.vehicle.service.VehicleAccessService;
import com.cargo.vehicle.service.AbacResponseMapper;
import com.cargo.vehicle.dto.AbacDataScope;
import com.cargo.vehicle.token.CurrentUser;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 二手车车源业务实现，使用租户隔离和乐观锁保护车源、报告与发布状态
 */
@Service
public class PreOwnedVehicleServiceImpl implements PreOwnedVehicleService {
    private final PreOwnedVehicleRepository repository;
    private final ObjectMapper mapper;
    private final OrganizationScopeClient organizationScopeClient;
    private final VehicleAuditRepository auditRepository;
    private final VehicleAccessService vehicleAccessService;

    /**
     * 创建二手车业务服务
     */
    public PreOwnedVehicleServiceImpl(PreOwnedVehicleRepository repository, ObjectMapper mapper,
                                      OrganizationScopeClient organizationScopeClient,
                                      VehicleAuditRepository auditRepository,
                                      VehicleAccessService vehicleAccessService) {
        this.repository = repository;
        this.mapper = mapper;
        this.organizationScopeClient = organizationScopeClient;
        this.auditRepository = auditRepository;
        this.vehicleAccessService = vehicleAccessService;
    }

    /** 使用权限中心返回的组织范围查询，并在 Service 输出边界执行字段遮蔽。 */
    @Override
    public VehiclePageResponse<Map<String, Object>> listManaged(
            CurrentUser user, Long organizationId, String status, int page, int pageSize,
            String requestId, String clientIp, String userAgent
    ) {
        AbacDataScope scope = vehicleAccessService.requireScope(
                user, "pre_owned_vehicle", organizationId, requestId, clientIp, userAgent);
        VehiclePageResponse<PreOwnedVehicle> result = listByOrganizations(
                user.tenantId(), scope.organizationIds(), status, page, pageSize);
        return new VehiclePageResponse<>(
                result.items().stream().map(item -> AbacResponseMapper.preOwned(item, scope)).toList(),
                result.total(), result.page(), result.pageSize());
    }

    @Override
    public Map<String, Object> detailManaged(
            CurrentUser user, long id, String requestId, String clientIp, String userAgent
    ) {
        PreOwnedVehicle vehicle = get(user.tenantId(), id);
        AbacDataScope scope = vehicleAccessService.requireScope(
                user, "pre_owned_vehicle", vehicle.getOrganizationId(), requestId, clientIp, userAgent);
        PreOwnedVehicleDetailResponse detail = managementDetail(user.tenantId(), id);
        return AbacResponseMapper.addMasked(
                AbacResponseMapper.preOwned(vehicle, scope), "acquisitionCost", detail.acquisitionCost(), scope);
    }

    @Override
    public PreOwnedVehicle createManaged(CurrentUser user, CreatePreOwnedVehicleRequest request, String requestId) {
        vehicleAccessService.requireTarget(user, "pre_owned_vehicle", request.organizationId(), requestId);
        return create(user.tenantId(), request);
    }

    @Override
    public PreOwnedVehicle updateManaged(CurrentUser user, long id, UpdatePreOwnedVehicleRequest request, String requestId) {
        requireManagedTarget(user, id, requestId);
        return update(user.tenantId(), id, request);
    }

    @Override
    public PreOwnedVehicle replaceReportManaged(
            CurrentUser user, long id, String requestId, UpdateInspectionReportRequest request
    ) {
        requireManagedTarget(user, id, requestId);
        return replaceReport(user.tenantId(), user.userId(), id, requestId, request);
    }

    @Override
    public PreOwnedVehicle publishManaged(CurrentUser user, long id, long version, String requestId) {
        requireManagedTarget(user, id, requestId);
        return publish(user.tenantId(), id, version);
    }

    @Override
    public PreOwnedVehicle unpublishManaged(CurrentUser user, long id, long version, String requestId) {
        requireManagedTarget(user, id, requestId);
        return unpublish(user.tenantId(), id, version);
    }

    @Override
    public void deleteDraftManaged(CurrentUser user, long id, long version, String requestId) {
        requireManagedTarget(user, id, requestId);
        deleteDraft(user.tenantId(), id, version);
    }

    private PreOwnedVehicle requireManagedTarget(CurrentUser user, long id, String requestId) {
        PreOwnedVehicle vehicle = get(user.tenantId(), id);
        vehicleAccessService.requireTarget(user, "pre_owned_vehicle", vehicle.getOrganizationId(), requestId);
        return vehicle;
    }

    /**
     * 创建二手车草稿
     */
    @Override
    @Transactional
    public PreOwnedVehicle create(long tenantId, CreatePreOwnedVehicleRequest request) {
        // 二手车车源只能归属启用的二手车门店
        organizationScopeClient.requireStore(tenantId, request.organizationId(), "PRE_OWNED");
        PreOwnedVehicle vehicle = new PreOwnedVehicle();
        vehicle.setTenantId(tenantId);
        vehicle.setOrganizationId(request.organizationId());
        vehicle.setBrand(request.brand().trim());
        vehicle.setSeries(request.series().trim());
        vehicle.setModel(request.model().trim());
        vehicle.setVin(request.vin().trim());
        vehicle.setVinHash(hash(request.vin().trim()));
        vehicle.setListedPrice(request.listedPrice());
        repository.create(vehicle);
        return vehicle;
    }

    /**
     * 按当前租户读取车源
     */
    @Override
    public PreOwnedVehicle get(long tenantId, long id) {
        return repository.findById(id, tenantId).orElseThrow(() -> notFound());
    }

    @Override
    public PreOwnedVehicleDetailResponse managementDetail(long tenantId, long id) {
        PreOwnedVehicle item = get(tenantId, id);
        BigDecimal acquisitionCost = repository.findAcquisitionCost(id, tenantId);
        return new PreOwnedVehicleDetailResponse(
                item.getId(),
                item.getTenantId(),
                item.getOrganizationId(),
                item.getBrand(),
                item.getSeries(),
                item.getModel(),
                item.getVin(),
                item.getListedPrice(),
                acquisitionCost,
                item.getConditionSummary(),
                item.getInspectionReportJson(),
                item.getStatus(),
                item.getVersion()
        );
    }

    /**
     * 读取买家展厅可见的已发布二手车
     */
    @Override
    public PublicPreOwnedVehicleResponse getPublished(long id) {
        PreOwnedVehicle vehicle = repository.findPublishedById(id).orElseThrow(() -> notFound());
        return toPublicResponse(vehicle);
    }

    /**
     * 更新可编辑草稿字段，null 表示保持原值
     */
    @Override
    @Transactional
    public PreOwnedVehicle update(long tenantId, long id, UpdatePreOwnedVehicleRequest request) {
        PreOwnedVehicle current = get(tenantId, id);
        if (request.version() == null) {
            throw conflict();
        }
        current.setBrand(request.brand() == null ? null : request.brand().trim());
        current.setSeries(request.series() == null ? null : request.series().trim());
        current.setModel(request.model() == null ? null : request.model().trim());
        current.setListedPrice(request.listedPrice());
        current.setVersion(request.version());
        if (repository.updateDraft(current) != 1) {
            throw conflict();
        }
        return get(tenantId, id);
    }

    /**
     * 直接覆盖当前检测报告
     */
    @Override
    @Transactional
    public PreOwnedVehicle replaceReport(long tenantId, long actorUserId, long id, String requestId, UpdateInspectionReportRequest request) {
        PreOwnedVehicle before = get(tenantId, id);
        try {
            String afterJson = mapper.writeValueAsString(request.report());
            if (repository.replaceReport(id, tenantId, afterJson, request.version()) != 1) {
                throw conflict();
            }
            auditRepository.recordReportReplacement(
                    tenantId,
                    actorUserId,
                    id,
                    before.getInspectionReportJson(),
                    afterJson,
                    requestId
            );
            auditRepository.createReportAuditOutbox(
                    UUID.randomUUID().toString(),
                    tenantId,
                    actorUserId,
                    id,
                    requestId
            );
            return get(tenantId, id);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException("检测报告序列化失败", exception);
        }
    }

    /**
     * 将草稿二手车发布到买家展厅
     */
    @Override
    @Transactional
    public PreOwnedVehicle publish(long tenantId, long id, long version) {
        if (repository.publish(id, tenantId, version) != 1) {
            throw conflict();
        }
        return get(tenantId, id);
    }

    /**
     * 将已发布二手车下架并退回草稿
     */
    @Override
    @Transactional
    public PreOwnedVehicle unpublish(long tenantId, long id, long version) {
        if (repository.unpublish(id, tenantId, version) != 1) {
            throw conflict();
        }
        return get(tenantId, id);
    }

    /**
     * 删除未发布的二手车草稿。
     */
    @Override
    @Transactional
    public void deleteDraft(long tenantId, long id, long version) {
        if (repository.deleteDraft(id, tenantId, version) != 1) {
            throw conflict();
        }
    }

    /**
     * 分页读取门户可见二手车，排除 VIN、成本和完整报告
     */
    @Override
    public VehiclePageResponse<PublicPreOwnedVehicleResponse> listPublished(String brand, int page, int pageSize) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(pageSize, 1), 100);
        String normalizedBrand = normalizeOptionalBrand(brand);
        int offset = (safePage - 1) * safeSize;
        List<PublicPreOwnedVehicleResponse> items = repository
                .findPublished(normalizedBrand, safeSize, offset)
                .stream()
                .map(this::toPublicResponse)
                .toList();
        long total = repository.countPublished(normalizedBrand);
        return new VehiclePageResponse<>(items, total, safePage, safeSize);
    }

    /**
     * 分页读取指定组织的二手车管理列表。
     */
    @Override
    public VehiclePageResponse<PreOwnedVehicle> listByOrganizations(
            long tenantId,
            List<Long> organizationIds,
            String status,
            int page,
            int pageSize
    ) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(pageSize, 1), 100);
        String validatedStatus = validateStatus(status);
        int offset = (safePage - 1) * safeSize;
        List<PreOwnedVehicle> items = repository.findByOrganizations(
                tenantId,
                organizationIds,
                validatedStatus,
                safeSize,
                offset
        );
        long total = repository.countByOrganizations(
                tenantId,
                organizationIds,
                validatedStatus
        );
        return new VehiclePageResponse<>(items, total, safePage, safeSize);
    }

    /**
     * 校验管理列表仅按当前三态筛选
     */
    private String validateStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalizedStatus = status.trim().toUpperCase();
        if (List.of("DRAFT", "PUBLISHED").contains(normalizedStatus)) {
            return normalizedStatus;
        }
        throw new BusinessException("INVALID_VEHICLE_STATUS", "车辆状态不合法", HttpStatus.BAD_REQUEST);
    }

    /** 将二手车实体转换为不包含 VIN、成本和检测报告的公开响应 */
    private PublicPreOwnedVehicleResponse toPublicResponse(PreOwnedVehicle vehicle) {
        return new PublicPreOwnedVehicleResponse(
                vehicle.getId(),
                vehicle.getBrand(),
                vehicle.getSeries(),
                vehicle.getModel(),
                vehicle.getListedPrice(),
                vehicle.getConditionSummary()
        );
    }

    /**
     * 将空白品牌筛选转换为未筛选
     */
    private String normalizeOptionalBrand(String brand) {
        return brand == null || brand.isBlank() ? null : brand.trim();
    }

    private String hash(String value) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private BusinessException notFound() {
        return new BusinessException("PREOWNED_NOT_FOUND", "二手车车源不存在", HttpStatus.NOT_FOUND);
    }

    private BusinessException conflict() {
        return new BusinessException("VERSION_CONFLICT", "车源状态已改变，请刷新后重试", HttpStatus.CONFLICT);
    }
}
