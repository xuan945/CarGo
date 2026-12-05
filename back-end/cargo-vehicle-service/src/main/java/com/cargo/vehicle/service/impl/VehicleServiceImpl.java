package com.cargo.vehicle.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.vehicle.client.OrganizationScopeClient;
import com.cargo.vehicle.dto.CreateVehicleRequest;
import com.cargo.vehicle.dto.PublicVehicleResponse;
import com.cargo.vehicle.dto.UpdateVehicleRequest;
import com.cargo.vehicle.dto.VehiclePageResponse;
import com.cargo.vehicle.dto.AbacDataScope;
import com.cargo.vehicle.entity.Vehicle;
import com.cargo.vehicle.repository.VehicleRepository;
import com.cargo.vehicle.service.VehicleService;
import com.cargo.vehicle.service.VehicleAccessService;
import com.cargo.vehicle.service.AbacResponseMapper;
import com.cargo.vehicle.token.CurrentUser;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 新车车源业务实现
 *
 * 管理新车草稿、发布、下架状态和门户已发布列表
 * 本类不信任客户端门店类型，创建前由组织服务复核
 */
@Service
public class VehicleServiceImpl implements VehicleService {
    private final VehicleRepository repository;
    private final OrganizationScopeClient organizationScopeClient;
    private final VehicleAccessService vehicleAccessService;

    /** 创建新车业务服务 */
    public VehicleServiceImpl(VehicleRepository repository, OrganizationScopeClient organizationScopeClient,
                              VehicleAccessService vehicleAccessService) {
        this.repository = repository;
        this.organizationScopeClient = organizationScopeClient;
        this.vehicleAccessService = vehicleAccessService;
    }

    /** 在 Service 层解析 ABAC 范围，并将范围作为 Repository 查询条件。 */
    @Override
    public VehiclePageResponse<Map<String, Object>> listManaged(
            CurrentUser user, Long organizationId, String brand, String status, int page, int pageSize,
            String requestId, String clientIp, String userAgent
    ) {
        AbacDataScope scope = vehicleAccessService.requireScope(
                user, "vehicle", organizationId, requestId, clientIp, userAgent);
        VehiclePageResponse<Vehicle> result = listByOrganizations(
                user.tenantId(), scope.organizationIds(), brand, status, page, pageSize);
        return new VehiclePageResponse<>(
                result.items().stream().map(item -> AbacResponseMapper.vehicle(item, scope)).toList(),
                result.total(), result.page(), result.pageSize());
    }

    /** 在返回管理详情前同时执行行级校验和列级安全映射。 */
    @Override
    public Map<String, Object> detailManaged(
            CurrentUser user, long id, String requestId, String clientIp, String userAgent
    ) {
        Vehicle vehicle = get(user.tenantId(), id);
        AbacDataScope scope = vehicleAccessService.requireScope(
                user, "vehicle", vehicle.getOrganizationId(), requestId, clientIp, userAgent);
        return AbacResponseMapper.vehicle(vehicle, scope);
    }

    @Override
    public Vehicle createManaged(CurrentUser user, CreateVehicleRequest request, String requestId) {
        vehicleAccessService.requireTarget(user, "vehicle", request.organizationId(), requestId);
        return create(user.tenantId(), request);
    }

    @Override
    public Vehicle updateManaged(CurrentUser user, long id, UpdateVehicleRequest request, String requestId) {
        requireManagedTarget(user, id, requestId);
        return update(user.tenantId(), id, request);
    }

    @Override
    public Vehicle publishManaged(CurrentUser user, long id, long version, String requestId) {
        requireManagedTarget(user, id, requestId);
        return publish(user.tenantId(), id, version);
    }

    @Override
    public Vehicle unpublishManaged(CurrentUser user, long id, long version, String requestId) {
        requireManagedTarget(user, id, requestId);
        return unpublish(user.tenantId(), id, version);
    }

    @Override
    public void deleteDraftManaged(CurrentUser user, long id, long version, String requestId) {
        requireManagedTarget(user, id, requestId);
        deleteDraft(user.tenantId(), id, version);
    }

    private Vehicle requireManagedTarget(CurrentUser user, long id, String requestId) {
        Vehicle vehicle = get(user.tenantId(), id);
        vehicleAccessService.requireTarget(user, "vehicle", vehicle.getOrganizationId(), requestId);
        return vehicle;
    }

    /** 创建新车草稿 */
    @Override
    @Transactional
    public Vehicle create(long tenantId, CreateVehicleRequest request) {
        // 仅启用的新车门店可以创建新车车源
        organizationScopeClient.requireStore(tenantId, request.organizationId(), "NEW_CAR");
        Vehicle vehicle = new Vehicle();
        vehicle.setTenantId(tenantId);
        vehicle.setOrganizationId(request.organizationId());
        vehicle.setBrand(request.brand().trim());
        vehicle.setSeries(request.series().trim());
        vehicle.setModel(request.model().trim());
        vehicle.setListedPrice(request.listedPrice());
        repository.create(vehicle);
        return vehicle;
    }

    /** 查询当前租户内的新车 */
    @Override
    public Vehicle get(long tenantId, long id) {
        return repository.find(id, tenantId).orElseThrow(this::notFound);
    }

    /** 读取买家展厅可见的已发布新车 */
    @Override
    public PublicVehicleResponse getPublished(long id) {
        Vehicle vehicle = repository.findPublishedById(id).orElseThrow(this::notFound);
        return new PublicVehicleResponse(
                vehicle.getId(),
                vehicle.getBrand(),
                vehicle.getSeries(),
                vehicle.getModel(),
                vehicle.getListedPrice()
        );
    }

    /** 更新可编辑的新车草稿 */
    @Override
    @Transactional
    public Vehicle update(long tenantId, long id, UpdateVehicleRequest request) {
        Vehicle vehicle = get(tenantId, id);
        if (request.version() == null) {
            throw versionConflict();
        }
        vehicle.setBrand(request.brand() == null ? null : request.brand().trim());
        vehicle.setSeries(request.series() == null ? null : request.series().trim());
        vehicle.setModel(request.model() == null ? null : request.model().trim());
        vehicle.setListedPrice(request.listedPrice());
        vehicle.setVersion(request.version());
        if (repository.updateDraft(vehicle) != 1) {
            throw versionConflict();
        }
        return get(tenantId, id);
    }

    /** 将草稿新车发布到买家展厅 */
    @Override
    @Transactional
    public Vehicle publish(long tenantId, long id, long version) {
        if (repository.publish(id, tenantId, version) != 1) {
            throw versionConflict();
        }
        return get(tenantId, id);
    }

    /** 将已发布新车下架并退回草稿 */
    @Override
    @Transactional
    public Vehicle unpublish(long tenantId, long id, long version) {
        if (repository.unpublish(id, tenantId, version) != 1) {
            throw versionConflict();
        }
        return get(tenantId, id);
    }

    /** 删除尚未发布的新车草稿。 */
    @Override
    @Transactional
    public void deleteDraft(long tenantId, long id, long version) {
        if (repository.deleteDraft(id, tenantId, version) != 1) {
            throw versionConflict();
        }
    }

    /** 分页查询门户可见新车 */
    @Override
    public VehiclePageResponse<PublicVehicleResponse> listPublished(String brand, int page, int pageSize) {
        int safePage = Math.max(page, 1);
        int safePageSize = Math.min(Math.max(pageSize, 1), 100);
        String normalizedBrand = normalizeOptionalBrand(brand);
        int offset = (safePage - 1) * safePageSize;
        List<PublicVehicleResponse> items = repository
                .findPublished(normalizedBrand, safePageSize, offset)
                .stream()
                .map(vehicle -> new PublicVehicleResponse(
                        vehicle.getId(),
                        vehicle.getBrand(),
                        vehicle.getSeries(),
                        vehicle.getModel(),
                        vehicle.getListedPrice()
                ))
                .toList();
        long total = repository.countPublished(normalizedBrand);
        return new VehiclePageResponse<>(items, total, safePage, safePageSize);
    }

    /** 分页读取 ABAC 已解析组织范围内的新车管理列表 */
    @Override
    public VehiclePageResponse<Vehicle> listByOrganizations(
            long tenantId,
            List<Long> organizationIds,
            String brand,
            String status,
            int page,
            int pageSize
    ) {
        int safePage = Math.max(page, 1);
        int safePageSize = Math.min(Math.max(pageSize, 1), 100);
        int offset = (safePage - 1) * safePageSize;
        String validatedStatus = validateStatus(status);
        List<Vehicle> items = repository.findByOrganizations(
                tenantId,
                organizationIds,
                brand,
                validatedStatus,
                safePageSize,
                offset
        );
        long total = repository.countByOrganizations(
                tenantId,
                organizationIds,
                brand,
                validatedStatus
        );
        return new VehiclePageResponse<>(items, total, safePage, safePageSize);
    }

    /** 校验管理列表仅按当前三态筛选 */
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

    /** 将空白品牌筛选转换为未筛选 */
    private String normalizeOptionalBrand(String brand) {
        return brand == null || brand.isBlank() ? null : brand.trim();
    }

    /** 创建车源不存在异常 */
    private BusinessException notFound() {
        return new BusinessException(
                "VEHICLE_NOT_FOUND",
                "新车车源不存在",
                HttpStatus.NOT_FOUND
        );
    }

    /** 创建并发冲突异常 */
    private BusinessException versionConflict() {
        return new BusinessException(
                "VERSION_CONFLICT",
                "车源状态已改变，请刷新后重试",
                HttpStatus.CONFLICT
        );
    }
}
