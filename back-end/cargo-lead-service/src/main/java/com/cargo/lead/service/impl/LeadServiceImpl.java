package com.cargo.lead.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.lead.client.OrganizationMembershipClient;
import com.cargo.lead.client.PermissionClient;
import com.cargo.lead.client.VehicleScopeClient;
import com.cargo.lead.dto.AssignLeadRequest;
import com.cargo.lead.dto.CreateLeadRequest;
import com.cargo.lead.dto.FollowLeadRequest;
import com.cargo.lead.dto.LeadDetailResponse;
import com.cargo.lead.dto.LeadPageResponse;
import com.cargo.lead.dto.LeadResponse;
import com.cargo.lead.dto.AbacDataScope;
import com.cargo.lead.entity.SalesLead;
import com.cargo.lead.repository.SalesLeadRepository;
import com.cargo.lead.service.LeadService;
import com.cargo.lead.service.LeadAbacResponseMapper;
import com.cargo.lead.token.AccessTokenVerifier;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 线索业务实现，维护明文联系方式、分配、跟进状态和审计。 */
@Service
public class LeadServiceImpl implements LeadService {
    private static final Set<String> LEAD_TYPES = Set.of("INQUIRY", "TEST_DRIVE");
    private static final Set<String> VEHICLE_TYPES = Set.of("NEW", "PRE_OWNED");
    private static final Set<String> STATUSES = Set.of(
            "NEW", "CONTACTED", "APPOINTED", "VISITED", "WON", "LOST"
    );
    private static final Map<String, Set<String>> STATUS_TRANSITIONS = Map.of(
            "NEW", Set.of("CONTACTED", "LOST"),
            "CONTACTED", Set.of("APPOINTED", "VISITED", "LOST"),
            "APPOINTED", Set.of("VISITED", "LOST"),
            "VISITED", Set.of("WON", "LOST")
    );

    private final VehicleScopeClient vehicleScopeClient;
    private final OrganizationMembershipClient organizationMembershipClient;
    private final PermissionClient permissionClient;
    private final SalesLeadRepository repository;
    private final LeadAbacDataScopeResolver scopeResolver;

    /** 创建线索业务服务。 */
    public LeadServiceImpl(
            VehicleScopeClient vehicleScopeClient,
            OrganizationMembershipClient organizationMembershipClient,
            PermissionClient permissionClient,
            SalesLeadRepository repository,
            LeadAbacDataScopeResolver scopeResolver
    ) {
        this.vehicleScopeClient = vehicleScopeClient;
        this.organizationMembershipClient = organizationMembershipClient;
        this.permissionClient = permissionClient;
        this.repository = repository;
        this.scopeResolver = scopeResolver;
    }

    /** 匿名创建询价或试驾预约，归属从已发布车辆获取。 */
    @Override
    @Transactional
    public LeadResponse create(CreateLeadRequest request) {
        String leadType = normalize(request.leadType());
        String vehicleType = normalize(request.vehicleType());
        if (!LEAD_TYPES.contains(leadType)) {
            throw badRequest("INVALID_LEAD_TYPE", "线索类型不合法");
        }
        if (!VEHICLE_TYPES.contains(vehicleType)) {
            throw badRequest("INVALID_VEHICLE_TYPE", "车源类型必须为 NEW 或 PRE_OWNED");
        }
        if ("TEST_DRIVE".equals(leadType) && request.appointmentAt() == null) {
            throw badRequest("APPOINTMENT_REQUIRED", "试驾预约必须填写时间");
        }

        VehicleScopeClient.Scope scope = vehicleScopeClient.requirePublished(vehicleType, request.vehicleId());
        String mobile = request.mobile().replaceAll("[ -]", "");
        SalesLead lead = new SalesLead();
        lead.setTenantId(scope.tenantId());
        lead.setOrganizationId(scope.organizationId());
        lead.setVehicleId(scope.vehicleId());
        lead.setVehicleType(vehicleType);
        lead.setLeadType(leadType);
        lead.setContactName(request.contactName().trim());
        lead.setMobile(mobile);
        lead.setAppointmentAt(request.appointmentAt());
        lead.setAssigneeUserId(resolveDefaultAssignee(scope.tenantId(), scope.organizationId()));
        repository.create(lead);
        lead.setStatus("NEW");
        lead.setVersion(0L);
        return toResponse(lead);
    }

    /** 解析线索 ABAC 范围并在 Repository 查询中应用组织和用户条件。 */
    @Override
    public LeadPageResponse listManaged(
            AccessTokenVerifier.CurrentUser user, long requestedOrganizationId, String status,
            int page, int pageSize, String requestId, String clientIp, String userAgent
    ) {
        // 从组织服务获取用户真实组织位置
        var context = organizationMembershipClient.getAbacContext(user.tenantId(), user.userId());
        // 调用ABAC范围解析器
        AbacDataScope scope = requireScope(
                user, context, requestedOrganizationId, requestId, clientIp, userAgent);
        // 配合前端动态渲染，提前获取每个按钮的权限
        boolean mayManageAnyLead = permissionClient.allowed(
                user, "sales_lead:assign", context.organizationId());
        // 根据 ABAC 算出的行级范围查询线索
        // list() 会把 tenantId、可见组织、需要本人匹配的组织、
        // userField/userId、状态和分页参数传给 SalesLeadRepository
        // 例如 scope.organizationIds() = [10, 12]，
        // scope.userRestrictedOrganizationIds() = [12]，
        // scope.userField() = "assignee_user_id"，
        // scope.userId() = 100，
        // 则组织 10 的线索可见；组织 12 只返回负责人为 100 的线索。
        LeadPageResponse result = list(
                user.tenantId(), user.userId(), scope.organizationIds(),
                scope.userRestrictedOrganizationIds(), status, page, pageSize,
                scope.userField(), scope.userId(), mayManageAnyLead);
        //
        return new LeadPageResponse(
                result.items().stream()
                        .map(item -> LeadAbacResponseMapper.mask(item, scope.fieldMasks()))
                        .toList(),
                result.total(), result.page(), result.pageSize());
    }

    /** 单条详情在 Service 内完成行级校验和列级遮蔽。 */
    @Override
    public LeadDetailResponse detailManaged(
            AccessTokenVerifier.CurrentUser user, long id, String requestId, String clientIp, String userAgent
    ) {
        SalesLead lead = repository.find(id, user.tenantId()).orElseThrow(this::notFound);
        var context = organizationMembershipClient.getAbacContext(user.tenantId(), user.userId());
        AbacDataScope scope = requireScope(
                user, context, lead.getOrganizationId(), requestId, clientIp, userAgent);
        boolean mayManageAnyLead = permissionClient.allowed(
                user, "sales_lead:assign", context.organizationId());
        LeadDetailResponse result = detail(
                user.tenantId(), user.userId(), id,
                scope.requiresUserMatch(lead.getOrganizationId()) ? scope.userField() : null,
                scope.userId(), mayManageAnyLead);
        return LeadAbacResponseMapper.mask(result, scope.fieldMasks());
    }

    @Override
    public LeadDetailResponse assignManaged(
            AccessTokenVerifier.CurrentUser user, long id, String requestId, AssignLeadRequest request,
            String clientIp, String userAgent
    ) {
        SalesLead lead = repository.find(id, user.tenantId()).orElseThrow(this::notFound);
        var context = organizationMembershipClient.getAbacContext(user.tenantId(), user.userId());
        AbacDataScope scope = requireScope(
                user, context, lead.getOrganizationId(), requestId, clientIp, userAgent);
        LeadDetailResponse result = assign(user.tenantId(), user.userId(), id, requestId, request);
        return LeadAbacResponseMapper.mask(result, scope.fieldMasks());
    }

    @Override
    public LeadResponse followManaged(
            AccessTokenVerifier.CurrentUser user, long id, String requestId, FollowLeadRequest request
    ) {
        SalesLead lead = repository.find(id, user.tenantId()).orElseThrow(this::notFound);
        var context = organizationMembershipClient.getAbacContext(user.tenantId(), user.userId());
        AbacDataScope scope = requireScope(
                user, context, lead.getOrganizationId(), requestId, null, null);
        boolean mayManageAnyLead = permissionClient.allowed(
                user, "sales_lead:assign", context.organizationId());
        return follow(
                user.tenantId(), user.userId(), id, requestId, request,
                scope.requiresUserMatch(lead.getOrganizationId()) ? scope.userField() : null,
                scope.userId(), mayManageAnyLead);
    }

    private AbacDataScope requireScope(
            AccessTokenVerifier.CurrentUser user,
            com.cargo.lead.dto.OrganizationAbacContext context,
            long targetOrganizationId,
            String requestId,
            String clientIp,
            String userAgent
    ) {
        AbacDataScope scope = scopeResolver.resolve(
                user, context, requestId, clientIp, userAgent);
        if (!scope.organizationIds().contains(targetOrganizationId)) {
            throw new BusinessException(
                    "POLICY_DENIED", "当前用户没有访问目标组织线索的权限", HttpStatus.FORBIDDEN);
        }
        return scope;
    }

    /**
     * 选择车辆所属组织中编号最小的可分配用户
     * 权限中心已联合有效成员、角色绑定和 sales_lead:assign 授权筛选候选人
     */
    private Long resolveDefaultAssignee(long tenantId, long organizationId) {
        return permissionClient.findLeadAssigneeUserIds(tenantId, organizationId)
                .stream()
                .filter(userId -> userId != null && userId > 0)
                .findFirst()
                .orElse(null);
    }

    /** 返回线索所属组织，供控制器构造权限决策请求。 */
    @Override
    public long organizationId(long tenantId, long id) {
        return repository.find(id, tenantId)
                .orElseThrow(this::notFound)
                .getOrganizationId();
    }

    /** 按租户查询线索详情，销售仅能访问分配给自己的线索。 */
    @Override
    public LeadDetailResponse detail(
            long tenantId,
            long viewerUserId,
            long id,
            String userField,
            Long scopedUserId,
            boolean mayManageAnyLead
    ) {
        SalesLead lead = repository.find(id, tenantId).orElseThrow(this::notFound);
        requireUserScope(lead, userField, scopedUserId);
        return toDetail(lead, mayManageAnyLead);
    }

    /** 分页查询指定组织的线索。 */
    @Override
    public LeadPageResponse list(
            long tenantId,
            long viewerUserId,
            List<Long> organizationIds,
            List<Long> userRestrictedOrganizationIds,
            String status,
            int page,
            int pageSize,
            String userField,
            Long scopedUserId,
            boolean mayManageAnyLead
    ) {
        int normalizedPage = Math.max(page, 1);
        int normalizedPageSize = Math.min(Math.max(pageSize, 1), 100);
        String normalizedStatus = normalizeOptionalStatus(status);
        String normalizedUserField = normalizeUserField(userField);
        List<LeadDetailResponse> items = repository.list(
                        tenantId,
                        organizationIds,
                        userRestrictedOrganizationIds,
                        normalizedStatus,
                        normalizedUserField,
                        scopedUserId,
                        normalizedPageSize,
                        (normalizedPage - 1) * normalizedPageSize
                ).stream()
                .map(lead -> toDetail(lead, mayManageAnyLead))
                .toList();
        long total = repository.count(
                tenantId,
                organizationIds,
                userRestrictedOrganizationIds,
                normalizedStatus,
                normalizedUserField,
                scopedUserId
        );
        return new LeadPageResponse(items, total, normalizedPage, normalizedPageSize);
    }

    /** 分配负责人，目标必须是线索所属门店的启用成员。 */
    @Override
    @Transactional
    public LeadDetailResponse assign(
            long tenantId,
            long actorUserId,
            long id,
            String requestId,
            AssignLeadRequest request
    ) {
        SalesLead lead = repository.find(id, tenantId).orElseThrow(this::notFound);
        if (lead.getAssigneeUserId() != null) {
            throw badRequest("LEAD_ALREADY_ASSIGNED", "该线索已有负责人，不能重复分配");
        }
        organizationMembershipClient.requireActiveMember(
                tenantId,
                lead.getOrganizationId(),
                request.assigneeUserId()
        );
        if (!permissionClient.canFollowLead(tenantId, request.assigneeUserId(), lead.getOrganizationId())) {
            throw badRequest("INVALID_LEAD_ASSIGNEE", "线索负责人必须是当前门店具备跟进权限的销售人员");
        }
        if (repository.assign(id, tenantId, request.assigneeUserId(), request.version()) != 1) {
            throw versionConflict();
        }
        repository.audit(tenantId, actorUserId, id, "ASSIGN", requestId);
        repository.createAuditOutbox(UUID.randomUUID().toString(), tenantId, actorUserId, id, "ASSIGN", requestId);
        return detail(tenantId, actorUserId, id, null, null, true);
    }

    /** 记录跟进备注并按状态机流转线索。 */
    @Override
    @Transactional
    public LeadResponse follow(
            long tenantId,
            long actorUserId,
            long id,
            String requestId,
            FollowLeadRequest request,
            String userField,
            Long scopedUserId,
            boolean mayManageAnyLead
    ) {
        SalesLead lead = repository.find(id, tenantId).orElseThrow(this::notFound);
        requireUserScope(lead, userField, scopedUserId);
        boolean currentAssignee = lead.getAssigneeUserId() != null
                && lead.getAssigneeUserId().equals(actorUserId);
        if (!currentAssignee && !mayManageAnyLead) {
            throw new BusinessException(
                    "LEAD_NOT_ASSIGNED",
                    "线索未分配给当前用户",
                    HttpStatus.FORBIDDEN
            );
        }

        String targetStatus = normalize(request.status());
        if (!STATUSES.contains(targetStatus) || !canTransition(lead.getStatus(), targetStatus)) {
            throw badRequest("INVALID_LEAD_STATUS_TRANSITION", "线索状态流转不合法");
        }
        if (repository.updateStatus(id, tenantId, targetStatus, request.version()) != 1) {
            throw versionConflict();
        }
        repository.addFollowUp(
                id,
                actorUserId,
                lead.getStatus(),
                targetStatus,
                request.content()
        );
        repository.audit(tenantId, actorUserId, id, "FOLLOW", requestId);
        repository.createAuditOutbox(UUID.randomUUID().toString(), tenantId, actorUserId, id, "FOLLOW", requestId);
        return toResponse(repository.find(id, tenantId).orElseThrow(this::notFound));
    }

    private LeadDetailResponse toDetail(
            SalesLead lead,
            boolean mayManageAnyLead
    ) {
        return new LeadDetailResponse(
                lead.getId(),
                lead.getVehicleId(),
                lead.getVehicleType(),
                lead.getOrganizationId(),
                lead.getLeadType(),
                lead.getContactName(),
                lead.getMobile(),
                lead.getStatus(),
                lead.getAssigneeUserId(),
                mayManageAnyLead,
                lead.getAppointmentAt(),
                lead.getVersion()
        );
    }

    private boolean canTransition(String fromStatus, String toStatus) {
        return STATUS_TRANSITIONS.getOrDefault(fromStatus, Set.of()).contains(toStatus);
    }

    private void requireUserScope(SalesLead lead, String userField, Long scopedUserId) {
        String normalizedUserField = normalizeUserField(userField);
        if (normalizedUserField == null) {
            return;
        }
        boolean matches = "assignee_user_id".equals(normalizedUserField)
                && scopedUserId != null
                && scopedUserId.equals(lead.getAssigneeUserId());
        if (!matches) {
            throw new BusinessException(
                    "POLICY_DENIED",
                    "当前线索不符合权限包配置的用户级归属条件",
                    HttpStatus.FORBIDDEN
            );
        }
    }

    private String normalizeUserField(String userField) {
        if (userField == null || userField.isBlank()) {
            return null;
        }
        String normalized = userField.trim().toLowerCase(Locale.ROOT);
        if (!"assignee_user_id".equals(normalized)) {
            throw new BusinessException(
                    "UNSUPPORTED_ABAC_USER_FIELD",
                    "权限包选择的线索用户归属字段不受当前服务支持",
                    HttpStatus.FORBIDDEN
            );
        }
        return normalized;
    }

    private String normalizeOptionalStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = normalize(status);
        if (!STATUSES.contains(normalized)) {
            throw badRequest("INVALID_LEAD_STATUS", "线索状态不合法");
        }
        return normalized;
    }

    private String normalize(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private LeadResponse toResponse(SalesLead lead) {
        return new LeadResponse(
                lead.getId(),
                lead.getVehicleId(),
                lead.getVehicleType(),
                lead.getOrganizationId(),
                lead.getLeadType(),
                lead.getStatus(),
                lead.getAssigneeUserId(),
                lead.getAppointmentAt(),
                lead.getVersion()
        );
    }

    private BusinessException versionConflict() {
        return new BusinessException("VERSION_CONFLICT", "线索已被其他请求修改", HttpStatus.CONFLICT);
    }

    private BusinessException notFound() {
        return new BusinessException("LEAD_NOT_FOUND", "线索不存在", HttpStatus.NOT_FOUND);
    }

    private BusinessException badRequest(String code, String message) {
        return new BusinessException(code, message, HttpStatus.BAD_REQUEST);
    }
}
