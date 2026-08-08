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
import com.cargo.lead.entity.SalesLead;
import com.cargo.lead.privacy.ContactPrivacyService;
import com.cargo.lead.repository.SalesLeadRepository;
import com.cargo.lead.service.LeadService;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 线索业务实现，保护联系方式并维护分配、跟进状态和审计。 */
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
    private final ContactPrivacyService privacyService;
    private final SalesLeadRepository repository;

    /** 创建线索业务服务。 */
    public LeadServiceImpl(
            VehicleScopeClient vehicleScopeClient,
            OrganizationMembershipClient organizationMembershipClient,
            PermissionClient permissionClient,
            ContactPrivacyService privacyService,
            SalesLeadRepository repository
    ) {
        this.vehicleScopeClient = vehicleScopeClient;
        this.organizationMembershipClient = organizationMembershipClient;
        this.permissionClient = permissionClient;
        this.privacyService = privacyService;
        this.repository = repository;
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
        lead.setContactNameCiphertext(privacyService.encrypt(request.contactName().trim()));
        lead.setMobileCiphertext(privacyService.encrypt(mobile));
        lead.setMobileHash(privacyService.mobileHash(mobile));
        lead.setAppointmentAt(request.appointmentAt());
        repository.create(lead);
        lead.setStatus("NEW");
        lead.setVersion(0L);
        return toResponse(lead);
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
            boolean mayManageAnyLead
    ) {
        SalesLead lead = repository.find(id, tenantId).orElseThrow(this::notFound);
        requireRelationship(lead, viewerUserId, mayManageAnyLead);
        return toDetail(lead, viewerUserId, mayManageAnyLead);
    }

    /** 分页查询指定组织的线索。 */
    @Override
    public LeadPageResponse list(
            long tenantId,
            long viewerUserId,
            long organizationId,
            String status,
            int page,
            int pageSize,
            boolean mayManageAnyLead
    ) {
        int normalizedPage = Math.max(page, 1);
        int normalizedPageSize = Math.min(Math.max(pageSize, 1), 100);
        String normalizedStatus = normalizeOptionalStatus(status);
        Long assigneeFilter = mayManageAnyLead ? null : viewerUserId;
        List<LeadDetailResponse> items = repository.list(
                        tenantId,
                        organizationId,
                        normalizedStatus,
                        assigneeFilter,
                        normalizedPageSize,
                        (normalizedPage - 1) * normalizedPageSize
                ).stream()
                .map(lead -> toDetail(lead, viewerUserId, mayManageAnyLead))
                .toList();
        long total = repository.count(tenantId, organizationId, normalizedStatus, assigneeFilter);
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
        return detail(tenantId, actorUserId, id, true);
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
            boolean mayManageAnyLead
    ) {
        SalesLead lead = repository.find(id, tenantId).orElseThrow(this::notFound);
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
            long viewerUserId,
            boolean mayViewAllContacts
    ) {
        boolean currentAssignee = lead.getAssigneeUserId() != null
                && lead.getAssigneeUserId().equals(viewerUserId);
        boolean revealContact = currentAssignee || mayViewAllContacts;
        String contactName = revealContact
                ? privacyService.decrypt(lead.getContactNameCiphertext())
                : "***";
        String mobile = revealContact
                ? privacyService.decrypt(lead.getMobileCiphertext())
                : "*******";
        return new LeadDetailResponse(
                lead.getId(),
                lead.getVehicleId(),
                lead.getVehicleType(),
                lead.getOrganizationId(),
                lead.getLeadType(),
                contactName,
                mobile,
                lead.getStatus(),
                lead.getAssigneeUserId(),
                mayViewAllContacts,
                lead.getAppointmentAt(),
                lead.getVersion()
        );
    }

    private boolean canTransition(String fromStatus, String toStatus) {
        return STATUS_TRANSITIONS.getOrDefault(fromStatus, Set.of()).contains(toStatus);
    }

    private void requireRelationship(SalesLead lead, long viewerUserId, boolean mayManageAnyLead) {
        boolean currentAssignee = lead.getAssigneeUserId() != null
                && lead.getAssigneeUserId().equals(viewerUserId);
        if (!currentAssignee && !mayManageAnyLead) {
            throw new BusinessException(
                    "LEAD_NOT_ASSIGNED",
                    "线索未分配给当前用户",
                    HttpStatus.FORBIDDEN
            );
        }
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
