package com.cargo.organization.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.common.event.AuditCreatedEvent;
import com.cargo.organization.client.AuthAccountClient;
import com.cargo.organization.client.PermissionClient;
import com.cargo.organization.dto.AddMembershipRequest;
import com.cargo.organization.dto.BatchAddMembershipRequest;
import com.cargo.organization.dto.CreateOrganizationRequest;
import com.cargo.organization.dto.OrganizationMembershipResponse;
import com.cargo.organization.dto.OrganizationMembershipPageResponse;
import com.cargo.organization.dto.MoveOrganizationRequest;
import com.cargo.organization.dto.OrganizationTreeNode;
import com.cargo.organization.dto.OrganizationContextResponse;
import com.cargo.organization.dto.UpdateMembershipStatusRequest;
import com.cargo.organization.dto.UpdateOrganizationRequest;
import com.cargo.organization.dto.CreateTenantRequest;
import com.cargo.organization.dto.TenantProvisionResponse;
import com.cargo.organization.dto.TenantSummaryResponse;
import com.cargo.organization.dto.CreateTenantUserRequest;
import com.cargo.organization.dto.CreatedTenantUserResponse;
import com.cargo.organization.dto.TenantUserSummaryResponse;
import com.cargo.organization.dto.LeadAssigneeCandidateResponse;
import com.cargo.organization.entity.Organization;
import com.cargo.organization.entity.OrganizationUserMembership;
import com.cargo.organization.entity.Tenant;
import com.cargo.organization.repository.OrganizationUserMembershipRepository;
import com.cargo.organization.repository.OrganizationRepository;
import com.cargo.organization.repository.OutboxEventRepository;
import com.cargo.organization.repository.TenantRepository;
import com.cargo.organization.service.OrganizationService;
import com.cargo.organization.token.CurrentUser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 组织管理业务实现。
 *
 * 以 access token 中的 tenantId 为边界，管理组织树和成员关系。
 * 本阶段只负责租户隔离与数据完整性；细粒度操作授权将在权限服务接入后补充。
 */
@Service
public class OrganizationServiceImpl implements OrganizationService {
    private static final Set<String> ORGANIZATION_TYPES = Set.of(
            "CLUSTER",
            "GROUP",
            "REGION",
            "SUBSIDIARY",
            "STORE"
    );
    private static final Map<String, Integer> ORGANIZATION_TYPE_LEVELS = Map.of(
            "CLUSTER", 0,
            "REGION", 1,
            "SUBSIDIARY", 2,
            "STORE", 3,
            "GROUP", 4
    );

    private final OrganizationRepository organizationRepository;
    private final OrganizationUserMembershipRepository membershipRepository;
    private final AuthAccountClient authAccountClient;
    private final OutboxEventRepository outboxEventRepository;
    private final PermissionClient permissionClient;
    private final TenantRepository tenantRepository;
    private final ObjectMapper objectMapper;

    /**
     * 创建组织业务服务。
     * Spring 注入组织、成员和角色的数据访问组件。
     */
    public OrganizationServiceImpl(
            OrganizationRepository organizationRepository,
            OrganizationUserMembershipRepository membershipRepository,
            AuthAccountClient authAccountClient,
            OutboxEventRepository outboxEventRepository,
            PermissionClient permissionClient,
            TenantRepository tenantRepository,
            ObjectMapper objectMapper
    ) {
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
        this.authAccountClient = authAccountClient;
        this.outboxEventRepository = outboxEventRepository;
        this.permissionClient = permissionClient;
        this.tenantRepository = tenantRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * 开通新租户并创建它的根组织、首个管理员账号和固定租户管理员角色。
     * 平台身份由权限中心的显式超级管理员配置校验，不能由普通租户策略替代。
     */
    @Override
    @Transactional
    public TenantProvisionResponse createTenant(CurrentUser currentUser, CreateTenantRequest request) {
        permissionClient.requirePlatformSuperAdmin(currentUser);
        String tenantCode = request.tenantCode().trim();
        if (tenantRepository.findByCode(tenantCode).isPresent()) {
            throw new BusinessException("TENANT_CODE_EXISTS", "租户编码已存在", HttpStatus.CONFLICT);
        }

        Tenant tenant = new Tenant(0L, tenantCode, request.tenantName().trim(), "NORMAL", "PENDING");
        try {
            tenantRepository.create(tenant);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException("TENANT_CODE_EXISTS", "租户编码已存在", HttpStatus.CONFLICT);
        }

        // 根组织是租户内所有成员关系的授权锚点，路径在获得自增主键后补全。
        Organization root = new Organization(
                0L, tenant.getId(), 0L, currentUser.userId(), null, "/", "CLUSTER", null,
                tenant.getName(), "ACTIVE", 0L
        );
        organizationRepository.create(root);
        Organization savedRoot = organizationRepository.findByTenantParentAndName(tenant.getId(), null, tenant.getName())
                .orElseThrow(() -> new IllegalStateException("租户根组织保存后无法读取"));
        String rootPath = "/" + savedRoot.getId() + "/";
        organizationRepository.updatePath(savedRoot.getId(), rootPath);
        organizationRepository.initializeOrganizationId(savedRoot.getId());
        root = new Organization(
                savedRoot.getId(), tenant.getId(), savedRoot.getId(), currentUser.userId(), null, rootPath, "CLUSTER", null,
                tenant.getName(), "ACTIVE", 0L
        );

        // 租户管理员必须是已有平台账号，并绑定平台级租户超级管理员角色
        authAccountClient.addUserToTenant(request.adminUserId(), tenant.getId());
        long roleId = permissionClient.initializePlatformTenantAdministratorPermissions(
                tenant.getId(),
                request.adminUserId(),
                root.getId()
        );

        // 平台超级管理员与首个租户超级管理员统一挂载到系统创建的集团根节点
        Set<Long> rootAdministratorUserIds = new HashSet<>(permissionClient.platformSuperAdminUserIds());
        rootAdministratorUserIds.add(request.adminUserId());
        for (Long platformAdminUserId : rootAdministratorUserIds) {
            authAccountClient.addUserToTenant(platformAdminUserId, tenant.getId());
            membershipRepository.create(
                    tenant.getId(),
                    root.getId(),
                    platformAdminUserId,
                    currentUser.userId()
            );
        }
        tenantRepository.updateStatus(tenant.getId(), "ACTIVE");

        recordEvent(tenant.getId(), currentUser.userId(), "tenant.changed", "tenant", tenant.getId(), "CREATED");
        recordEvent(tenant.getId(), currentUser.userId(), "organization.changed", "organization", root.getId(), "CREATED");
        return new TenantProvisionResponse(tenant.getId(), tenant.getTenantCode(), tenant.getName(), "ACTIVE",
                root.getId(), request.adminUserId(), roleId);
    }

    /** 查询平台可管理的租户列表 */
    @Override
    public List<TenantSummaryResponse> getTenants(CurrentUser currentUser) {
        permissionClient.requirePlatformSuperAdmin(currentUser);
        return tenantRepository.findAll().stream()
                .map(tenant -> new TenantSummaryResponse(
                        tenant.getId(), tenant.getTenantCode(), tenant.getName(), tenant.getTenantType(), tenant.getStatus()
                ))
                .toList();
    }

    /** 创建普通用户并加入选定租户，但不默认挂载任何组织节点。 */
    @Override
    @Transactional
    public CreatedTenantUserResponse createTenantUser(
            CurrentUser currentUser,
            CreateTenantUserRequest request
    ) {
        permissionClient.requirePlatformSuperAdmin(currentUser);
        if (request.tenantId() == null) {
            return authAccountClient.createTenantUser(request);
        }
        Tenant tenant = tenantRepository.findAll().stream()
                .filter(item -> item.getId() == request.tenantId() && "ACTIVE".equals(item.getStatus()))
                .findFirst()
                .orElseThrow(() -> new BusinessException("TENANT_NOT_FOUND", "目标租户不存在或未启用", HttpStatus.NOT_FOUND));
        return authAccountClient.createTenantUser(request);
    }

    @Override
    public List<TenantUserSummaryResponse> searchPlatformUsers(CurrentUser currentUser, String keyword) {
        permissionClient.requirePlatformSuperAdmin(currentUser);
        return authAccountClient.searchActiveUsers(keyword);
    }

    @Override
    public List<TenantUserSummaryResponse> getTenantUsers(CurrentUser currentUser, String keyword) {
        // 先确定调用者可以读取的组织范围，禁止门店角色获取整个租户的用户目录。
        List<Organization> organizations = organizationRepository.findAllByTenantId(currentUser.tenantId());
        boolean canReadWholeTenant = permissionClient.isAllowed(currentUser, "organization:read", null);
        if (canReadWholeTenant) {
            // 租户管理员需要看到已加入租户但尚未分配组织的成员，便于重新挂载。
            return authAccountClient.findTenantUsers(currentUser.tenantId(), keyword);
        }
        List<Organization> readableOrganizations = organizations.stream()
                .filter(organization -> permissionClient.isAllowed(
                        currentUser,
                        "organization:read",
                        organization.getId()
                ))
                .toList();
        if (readableOrganizations.isEmpty()) {
            throw new BusinessException("PERMISSION_DENIED", "当前用户没有查看组织成员的权限", HttpStatus.FORBIDDEN);
        }

        // 仅返回可读取组织中的有效成员，账号详情仍由认证服务统一提供。
        Set<Long> readableUserIds = new HashSet<>();
        for (Organization organization : readableOrganizations) {
            membershipRepository.findActiveByOrganizationId(organization.getId())
                    .forEach(membership -> readableUserIds.add(membership.getUserId()));
        }
        return authAccountClient.findTenantUsers(currentUser.tenantId(), keyword).stream()
                .filter(user -> readableUserIds.contains(user.id()))
                .toList();
    }

    /** 查询当前组织及有效子组织中可用于线索分配的启用成员。 */
    @Override
    public List<LeadAssigneeCandidateResponse> getLeadAssigneeCandidates(CurrentUser currentUser, long organizationId) {
        permissionClient.requirePermission(currentUser, "sales_lead:assign", organizationId);
        Organization root=requireOrganization(currentUser.tenantId(),organizationId);
        Map<Long,Organization> organizations=organizationRepository.findAllByTenantId(currentUser.tenantId()).stream()
                .collect(java.util.stream.Collectors.toMap(Organization::getId,item -> item));
        if (!isEffectivelyActive(root, organizations)) {
            throw new BusinessException("ORGANIZATION_DISABLED", "当前组织已停用，不能分配线索", HttpStatus.CONFLICT);
        }
        List<Long> organizationIds=new ArrayList<>();
        organizationIds.add(root.getId());
        organizationIds.addAll(organizationRepository.findEffectiveDescendantIds(currentUser.tenantId(),root.getId()));
        List<OrganizationUserMembership> memberships=organizationIds.stream()
                .flatMap(id -> membershipRepository.findActiveByOrganizationId(id).stream())
                .toList();
        List<Long> memberUserIds=memberships.stream().map(OrganizationUserMembership::getUserId).distinct().toList();
        Map<Long,TenantUserSummaryResponse> users=authAccountClient.findActiveUsersByIds(memberUserIds).stream()
                .collect(java.util.stream.Collectors.toMap(TenantUserSummaryResponse::id,item -> item,(left,right) -> left));
        return memberships.stream()
                .map(membership -> {
                    TenantUserSummaryResponse user=users.get(membership.getUserId());
                    Organization memberOrganization=organizations.get(membership.getOrganizationId());
                    return user == null || memberOrganization == null ? null : new LeadAssigneeCandidateResponse(
                            user.id(),memberOrganization.getId(),memberOrganization.getName(),user.username(),user.fullName()
                    );
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    @Override
    public List<TenantUserSummaryResponse> searchAllUsers(CurrentUser currentUser, String keyword) {
        // 成员选择器按产品规则检索全量账号；控制器仍会验证调用者登录身份。
        return authAccountClient.searchActiveUsers(keyword);
    }

    @Override
    public void addUserToCurrentTenant(CurrentUser currentUser, long userId) {
        permissionClient.requirePermissionAdministrator(currentUser);
        // 内部认证服务会校验账号启用状态，并通过幂等写入建立租户成员关系。
        authAccountClient.addUserToTenant(userId, currentUser.tenantId());
    }

    /**
     * 查询当前租户的完整组织树。
     * 将数据库扁平记录在内存中组装为树形响应。
     */
    @Override
    public List<OrganizationTreeNode> getTree(CurrentUser currentUser) {
        // 只读取当前 access token 所属租户的组织，防止跨租户树泄露
        List<Organization> organizations = organizationRepository.findAllByTenantId(currentUser.tenantId());
        boolean canReadWholeTenant = permissionClient.isAllowed(currentUser, "organization:read", null);
        if (!canReadWholeTenant) {
            organizations = filterReadableOrganizations(currentUser, organizations);
        }
        Map<Long, OrganizationTreeNode> nodesById = new HashMap<>();
        List<OrganizationTreeNode> roots = new ArrayList<>();

        // 第一轮为每个扁平数据库记录创建节点索引
        for (Organization organization : organizations) {
            OrganizationTreeNode node = new OrganizationTreeNode(
                    organization.getId(),
                    organization.getParentId(),
                    organization.getOrgType(),
                    organization.getName(),
                    organization.getStatus(),
                    organization.getStoreBusinessType(),
                    organization.getVersion()
            );
            nodesById.put(organization.getId(), node);
        }

        // 第二轮按 parentId 挂载节点，得到最终树形结构
        for (Organization organization : organizations) {
            OrganizationTreeNode node = nodesById.get(organization.getId());
            // 根节点，允许多个
            if (organization.getParentId() == null) {
                roots.add(node);
                continue;
            }

            OrganizationTreeNode parent = nodesById.get(organization.getParentId());
            if (parent == null) {
                throw new IllegalStateException("组织树存在缺失的父节点");
            }
            parent.getChildren().add(node);
        }
        return roots;
    }

    /** 左上角组织切换仅返回当前用户有效成员关系所属的组织。 */
    @Override
    public List<OrganizationContextResponse> getMyContexts(CurrentUser currentUser) {
        return membershipRepository.findActiveContextsByUser(currentUser.tenantId(), currentUser.userId());
    }

    /**
     * 在当前租户下创建组织节点。
     * 校验父节点、组织类型和名称后生成物化路径。
     */
    @Override
    @Transactional
    public Organization createOrganization(CurrentUser currentUser, CreateOrganizationRequest request) {
        // 新建节点前由权限中心检查租户范围的创建权限
        permissionClient.requirePermission(currentUser, "organization:create", request.parentId());
        // 先规范化类型，避免同一枚举因大小写产生不同数据
        String orgType = request.orgType().trim().toUpperCase();
        if (!ORGANIZATION_TYPES.contains(orgType)) {
            throw invalidOrganizationType();
        }

        // 父组织必须属于当前租户，子节点路径继承父节点路径
        String name = request.name().trim();
        Organization parent = findWritableParent(currentUser.tenantId(), request.parentId());
        validateOrganizationPlacement(orgType, parent);
        String storeBusinessType = normalizeStoreBusinessType(orgType, request.storeBusinessType());
        String initialPath = parent == null ? "/" : parent.getPath();

        Organization newOrganization = new Organization(
                0L,
                currentUser.tenantId(),
                0L,
                currentUser.userId(),
                request.parentId(),
                initialPath,
                orgType,
                storeBusinessType,
                name,
                "ACTIVE",
                0L
        );

        // 数据库唯一键处理同级组织名称的并发重复创建
        try {
            organizationRepository.create(newOrganization);
        } catch (DuplicateKeyException exception) {
            throw organizationNameExists();
        }

        // 插入后读取数据库生成的组织 ID，补全路径
        Organization savedOrganization = organizationRepository.findByTenantParentAndName(
                        currentUser.tenantId(),
                        request.parentId(),
                        name
                )
                .orElseThrow(() -> new IllegalStateException("组织保存后无法读取"));

        // 路径是树查询加速索引，例如根节点 /1/，子节点 /1/5/
        String path = initialPath + savedOrganization.getId() + "/";
        organizationRepository.updatePath(savedOrganization.getId(), path);
        organizationRepository.initializeOrganizationId(savedOrganization.getId());
        Organization result = new Organization(
                savedOrganization.getId(),
                savedOrganization.getTenantId(),
                savedOrganization.getId(),
                currentUser.userId(),
                savedOrganization.getParentId(),
                path,
                savedOrganization.getOrgType(),
                savedOrganization.getStoreBusinessType(),
                savedOrganization.getName(),
                savedOrganization.getStatus(),
                savedOrganization.getVersion()
        );
        recordEvent(currentUser.tenantId(), currentUser.userId(), "organization.changed", "organization", result.getId(), "CREATED");
        return result;
    }

    /**
     * 将用户加入当前租户的组织。
     * 创建成员关系后使用请求角色列表完成角色分配。
     */
    @Override
    @Transactional
    public OrganizationMembershipResponse addMembership(
            CurrentUser currentUser,
            long organizationId,
            AddMembershipRequest request
    ) {
        // 添加成员前由权限中心校验目标组织范围
        permissionClient.requirePermissionAdministrator(currentUser);
        // 检测组织和角色均属于当前租户
        requireWritableOrganization(currentUser.tenantId(), organizationId);

        // 不信任客户端传入的用户 ID，必须由认证服务确认账号状态和租户
        authAccountClient.requireActiveUser(request.userId(), currentUser.tenantId());

        return persistMembership(currentUser, organizationId, request.userId(), false);
    }

    /**
     * 按用户 ID 固定顺序批量挂载成员，整个批次成功或回滚。
     * 已挂载成员按幂等成功处理，避免重复选择导致其余新成员回滚。
     */
    @Override
    @Transactional
    public List<OrganizationMembershipResponse> addMemberships(
            CurrentUser currentUser,
            long organizationId,
            BatchAddMembershipRequest request
    ) {
        permissionClient.requirePermissionAdministrator(currentUser);
        requireWritableOrganization(currentUser.tenantId(), organizationId);

        List<Long> userIds = request.userIds().stream().distinct().sorted().toList();
        // 在开始数据库写入前完成全部账号校验，避免持锁期间调用远程认证服务
        for (Long userId : userIds) {
            authAccountClient.requireActiveUser(userId, currentUser.tenantId());
        }

        List<OrganizationMembershipResponse> memberships = new ArrayList<>();
        for (Long userId : userIds) {
            memberships.add(persistMembership(currentUser, organizationId, userId, true));
        }
        return memberships;
    }

    /** 创建、恢复或幂等读取单个组织成员关系。 */
    private OrganizationMembershipResponse persistMembership(
            CurrentUser currentUser,
            long organizationId,
            long userId,
            boolean allowExisting
    ) {
        // 同一成员被移除或停用后允许重新挂载；只有已启用关系才视为重复添加。
        OrganizationUserMembership existing = membershipRepository
                .findByTenantAndUser(currentUser.tenantId(), userId).orElse(null);
        if (existing != null) {
            if (existing.getOrganizationId() != organizationId) {
                throw new BusinessException(
                        "USER_ALREADY_ASSIGNED_TO_ORGANIZATION",
                        "该用户已加入当前租户的其他组织节点，请先移除原成员关系",
                        HttpStatus.CONFLICT
                );
            }
            if ("ACTIVE".equals(existing.getStatus())) {
                if (allowExisting) {
                    return toMembershipResponse(existing);
                }
                throw memberAlreadyExists();
            }
            membershipRepository.updateStatus(existing.getId(), "ACTIVE", existing.getVersion());
        } else if (membershipRepository.restoreByTenantAndUser(
                currentUser.tenantId(), organizationId, userId, currentUser.userId()
        ) == 0) {
            membershipRepository.create(currentUser.tenantId(), organizationId, userId, currentUser.userId());
        }

        // 读取生成的成员关系 ID，再写入角色关系表
        OrganizationUserMembership membership = membershipRepository.findByOrganizationAndUser(organizationId, userId)
                .orElseThrow(() -> new IllegalStateException("成员保存后无法读取"));
        recordMembershipEvent(currentUser.tenantId(), currentUser.userId(), membership, List.of());
        return toMembershipResponse(membership);
    }

    /**
     * 修改一个组织节点的基础属性。
     * 名称、类型与状态均按当前数据和版本号进行校验。
     */
    @Override
    @Transactional
    public Organization updateOrganization(
            CurrentUser currentUser,
            long organizationId,
            UpdateOrganizationRequest request
    ) {
        // 编辑组织前由权限中心校验目标组织范围
        permissionClient.requirePermission(currentUser, "organization:update", organizationId);
        // 先读取目标组织，确保它属于当前租户
        Organization organization = requireOrganization(currentUser.tenantId(), organizationId);
        // 乐观锁防止并发覆盖
        if (organization.getVersion() != request.version()) {
            throw versionConflict();
        }

        // 只修改传值字段
        String name = request.name() == null ? organization.getName() : request.name().trim();
        String orgType = request.orgType() == null
                ? organization.getOrgType()
                : normalizeOrganizationType(request.orgType());
        String status = request.status() == null
                ? organization.getStatus()
                : normalizeOrganizationStatus(request.status());
        String storeBusinessType = request.storeBusinessType() == null
                ? organization.getStoreBusinessType()
                : request.storeBusinessType();
        storeBusinessType = normalizeStoreBusinessType(orgType, storeBusinessType);

        // 恢复组织时只要求祖先启用，其他修改要求当前组织和全部祖先均启用
        boolean isReactivating = "DISABLED".equals(organization.getStatus()) && "ACTIVE".equals(status);
        requireActiveOrganizationPath(organization, !isReactivating);
        Organization parent = organization.getParentId() == null
                ? null
                : requireOrganization(currentUser.tenantId(), organization.getParentId());
        validateOrganizationPlacement(orgType, parent);
        validateDirectChildrenPlacement(currentUser.tenantId(), organization, orgType);

        Organization changedOrganization = new Organization(
                organization.getId(),
                organization.getTenantId(),
                organization.getOrganizationId(),
                organization.getOwnerUserId(),
                organization.getParentId(),
                organization.getPath(),
                orgType,
                storeBusinessType,
                name,
                status,
                organization.getVersion()
        );
        try {
            // 写库
            int affectedRows = organizationRepository.update(changedOrganization, request.version());
            if (affectedRows != 1) {
                throw versionConflict();
            }
        } catch (DuplicateKeyException exception) {
            throw organizationNameExists();
        }
        changedOrganization.setVersion(organization.getVersion() + 1);
        // outBox 发布事件
        recordEvent(currentUser.tenantId(), currentUser.userId(), "organization.changed", "organization", organizationId, "UPDATED");
        // 如果状态变化则需要跨服务停用/启用当前调整的组织的子树
        if (!organization.getStatus().equals(status)) {
            recordOrganizationStatusEvent(changedOrganization);
        }
        return changedOrganization;
    }

    /**
     * 更新成员的启用状态。
     * 停用成员保留历史关系，不删除其账号。
     */
    @Override
    @Transactional
    public OrganizationMembershipResponse updateMembershipStatus(
            CurrentUser currentUser,
            long membershipId,
            UpdateMembershipStatusRequest request
    ) {
        // 成员-组织关系表中查找成员关系是否存在，并验证当前管理员用户是否有权限
        OrganizationUserMembership membershipForPermission = membershipRepository.findById(membershipId)
                .orElseThrow(this::memberNotFound);
        permissionClient.requirePermissionAdministrator(currentUser);
        // 通过成员所属组织复核租户边界
        OrganizationUserMembership membership = membershipForPermission;
        requireWritableOrganization(currentUser.tenantId(), membership.getOrganizationId());
        if (membership.getVersion() != request.version()) {
            throw versionConflict();
        }

        String status = normalizeMemberStatus(request.status());
        int affectedRows = membershipRepository.updateStatus(membershipId, status, request.version());
        if (affectedRows != 1) {
            throw versionConflict();
        }
        membership.setStatus(status);
        membership.setVersion(membership.getVersion() + 1);
        recordMembershipEvent(currentUser.tenantId(), currentUser.userId(), membership, List.of());
        return toMembershipResponse(membership);
    }

    /**
     * 移除一个成员关系及全部组织内角色。
     * 用户账号由认证服务继续保留和管理。
     */
    @Override
    @Transactional
    public void removeMembership(CurrentUser currentUser, long membershipId) {
        // 移除成员前由权限中心校验成员所属组织范围
        OrganizationUserMembership membershipForPermission = membershipRepository.findById(membershipId)
                .orElseThrow(this::memberNotFound);
        permissionClient.requirePermissionAdministrator(currentUser);
        // 成员所属组织必须属于当前租户
        OrganizationUserMembership membership = membershipForPermission;
        requireWritableOrganization(currentUser.tenantId(), membership.getOrganizationId());

        // 先移除角色关系，避免逻辑删除成员后留下无主授权
        membershipRepository.logicalDelete(membership.getId());
        membership.setStatus("REMOVED");
        recordMembershipEvent(currentUser.tenantId(), currentUser.userId(), membership, List.of());
    }

    /**
     * 逻辑删除一个组织节点。
     * 仅允许删除没有下级节点和有效成员的组织。
     */
    @Override
    @Transactional
    public void deleteOrganization(CurrentUser currentUser, long organizationId, long version) {
        // 删除组织前由权限中心校验目标组织范围
        permissionClient.requirePermission(currentUser, "organization:delete", organizationId);
        // 先读取组织并校验请求版本
        Organization organization = requireWritableOrganization(currentUser.tenantId(), organizationId);
        if (organization.getVersion() != version) {
            throw versionConflict();
        }

        // 叶子组织且没有任何未删除成员关系才允许删除，停用成员也必须先移除。
        boolean hasChildren = organizationRepository.countChildren(currentUser.tenantId(), organizationId) > 0;
        boolean hasMembers = membershipRepository.countExistingByOrganizationId(organizationId) > 0;
        if (hasChildren || hasMembers) {
            throw organizationDeleteConflict();
        }

        int affectedRows = organizationRepository.logicalDelete(currentUser.tenantId(), organizationId, version);
        if (affectedRows != 1) {
            throw versionConflict();
        }
        recordEvent(currentUser.tenantId(), currentUser.userId(), "organization.deleted", "organization", organizationId, "DELETED");
    }

    /**
     * 移动组织节点并更新其整个子树的物化路径。
     * 目标父节点不能是自身或自身的后代节点。
     */
    @Override
    @Transactional
    public Organization moveOrganization(
            CurrentUser currentUser,
            long organizationId,
            MoveOrganizationRequest request
    ) {
        // 移动组织前由权限中心校验源组织范围
        permissionClient.requirePermission(currentUser, "organization:move", organizationId);
        // 读取源组织并先拒绝过期的编辑版本
        Organization source = requireWritableOrganization(currentUser.tenantId(), organizationId);
        if (source.getVersion() != request.version()) {
            throw versionConflict();
        }

        // 根节点移动不需要父节点，非根节点必须是当前租户启用组织
        Organization targetParent = findWritableParent(currentUser.tenantId(), request.parentId());
        if (targetParent != null) {
            permissionClient.requirePermission(currentUser, "organization:move", targetParent.getId());
        }
        // 目标父节点不能是自身或自身的后代节点
        if (targetParent != null && targetParent.getPath().startsWith(source.getPath())) {
            throw organizationMoveCycle();
        }
        validateOrganizationPlacement(source.getOrgType(), targetParent);

        // 新路径由目标父路径和当前节点 ID 构成
        String newPath = targetParent == null
                ? "/" + source.getId() + "/"
                : targetParent.getPath() + source.getId() + "/";
        int affectedRows = organizationRepository.move(
                currentUser.tenantId(), source.getId(), request.parentId(), newPath, request.version()
        );
        if (affectedRows != 1) {
            throw versionConflict();
        }

        // 子节点路径保留自身后缀，只替换祖先路径前缀
        organizationRepository.updateDescendantPaths(
                currentUser.tenantId(), source.getId(), source.getPath(), newPath
        );
        source.setParentId(request.parentId());
        source.setPath(newPath);
        source.setVersion(source.getVersion() + 1);
        recordEvent(currentUser.tenantId(), currentUser.userId(), "organization.changed", "organization", organizationId, "MOVED");
        return source;
    }

    /**
     * 分页读取组织成员关系。
     * 分页参数和状态条件由服务层统一校验，避免无界查询。
     */
    @Override
    public OrganizationMembershipPageResponse getMemberships(
            CurrentUser currentUser,
            long organizationId,
            int page,
            int pageSize,
            String status
    ) {
        // 成员列表遵循目标组织的读取范围，不要求权限配置器管理员身份。
        permissionClient.requirePermission(currentUser, "organization:read", organizationId);
        requireOrganization(currentUser.tenantId(), organizationId);
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw invalidPagination();
        }

        // 状态为空时不加筛选，非空时必须是允许的成员状态
        String normalizedStatus = status == null || status.isBlank() ? null : normalizeMemberStatus(status);
        int offset = (page - 1) * pageSize;
        long total = membershipRepository.countByOrganizationIdAndStatus(organizationId, normalizedStatus);
        List<OrganizationUserMembership> memberships = membershipRepository.findPageByOrganizationId(
                organizationId, normalizedStatus, pageSize, offset
        );
        List<OrganizationMembershipResponse> items = memberships.stream().map(this::toMembershipResponse).toList();
        return new OrganizationMembershipPageResponse(page, pageSize, total, items);
    }

    /**
     * 查找父组织。
     * 根组织不需要父节点；非根组织必须位于当前租户且处于启用状态。
     */
    private Organization findWritableParent(long tenantId, Long parentId) {
        if (parentId == null) {
            return null;
        }

        return requireWritableOrganization(tenantId, parentId);
    }

    /**
     * 规范化并校验组织类型。
     * 只接受产品定义的四种层级类型。
     */
    private String normalizeOrganizationType(String value) {
        String orgType = value.trim().toUpperCase();
        if (!ORGANIZATION_TYPES.contains(orgType)) {
            throw invalidOrganizationType();
        }
        return orgType;
    }

    /**
     * 规范化门店业务类型。
     * 只有 STORE 节点可配置新车或二手车业务类型，其他组织必须保持为空。
     */
    private String normalizeStoreBusinessType(String organizationType, String value) {
        if (!"STORE".equals(organizationType)) {
            if (value != null && !value.isBlank()) {
                throw new BusinessException("INVALID_STORE_BUSINESS_TYPE", "仅门店组织可以设置门店业务类型", HttpStatus.UNPROCESSABLE_ENTITY);
            }
            return null;
        }
        if (value == null || value.isBlank()) {
            throw new BusinessException("STORE_BUSINESS_TYPE_REQUIRED", "门店组织必须设置门店业务类型", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        String storeBusinessType = value.trim().toUpperCase();
        if (!Set.of("NEW_CAR", "PRE_OWNED").contains(storeBusinessType)) {
            throw new BusinessException("INVALID_STORE_BUSINESS_TYPE", "门店业务类型仅支持 NEW_CAR 或 PRE_OWNED", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return storeBusinessType;
    }

    /**
     * 校验组织类型与父节点是否满足固定层级
     *
     * CLUSTER 只能作为根节点，后续层级必须依次为 REGION、SUBSIDIARY、STORE、GROUP
     */
    private void validateOrganizationPlacement(String organizationType, Organization parent) {
        int organizationLevel = ORGANIZATION_TYPE_LEVELS.get(organizationType);
        if (parent == null) {
            if (organizationLevel != 0) {
                throw invalidOrganizationHierarchy();
            }
            return;
        }
        int parentLevel = ORGANIZATION_TYPE_LEVELS.get(parent.getOrgType());
        if (organizationLevel != parentLevel + 1) {
            throw invalidOrganizationHierarchy();
        }
    }

    /**
     * 修改组织类型时校验其直接子节点仍符合层级约束
     */
    private void validateDirectChildrenPlacement(
            long tenantId,
            Organization organization,
            String nextOrganizationType
    ) {
        for (Organization candidate : organizationRepository.findAllByTenantId(tenantId)) {
            if (candidate.getParentId() == null || candidate.getParentId() != organization.getId()) {
                continue;
            }
            Organization prospectiveParent = new Organization(
                    organization.getId(),
                    organization.getTenantId(),
                    organization.getOrganizationId(),
                    organization.getOwnerUserId(),
                    organization.getParentId(),
                    organization.getPath(),
                    nextOrganizationType,
                    organization.getStoreBusinessType(),
                    organization.getName(),
                    organization.getStatus(),
                    organization.getVersion()
            );
            validateOrganizationPlacement(candidate.getOrgType(), prospectiveParent);
        }
    }

    /**
     * 规范化并校验组织状态。
     * 组织只能处于启用或停用状态。
     */
    private String normalizeOrganizationStatus(String value) {
        String status = value.trim().toUpperCase();
        if (!Set.of("ACTIVE", "DISABLED").contains(status)) {
            throw invalidOrganizationStatus();
        }
        return status;
    }

    /**
     * 规范化并校验成员状态。
     * 成员只能处于启用或停用状态。
     */
    private String normalizeMemberStatus(String value) {
        String status = value.trim().toUpperCase();
        if (!Set.of("ACTIVE", "INACTIVE").contains(status)) {
            throw invalidMemberStatus();
        }
        return status;
    }

    /**
     * 读取并校验组织租户归属。
     * 不存在或跨租户的组织均返回相同的不存在错误。
     */
    private Organization requireOrganization(long tenantId, long organizationId) {
        return organizationRepository.findByIdAndTenantId(organizationId, tenantId)
                .orElseThrow(this::organizationNotFound);
    }

    /**
     * 读取组织并要求自身及全部祖先处于启用状态
     */
    private Organization requireWritableOrganization(long tenantId, long organizationId) {
        Organization organization = requireOrganization(tenantId, organizationId);
        requireActiveOrganizationPath(organization, true);
        return organization;
    }

    /**
     * 校验组织物化路径中不存在已停用节点
     */
    private void requireActiveOrganizationPath(Organization organization, boolean includeSelf) {
        long inactiveCount = organizationRepository.countInactiveAncestors(
                organization.getTenantId(),
                organization.getId(),
                organization.getPath(),
                includeSelf
        );
        if (inactiveCount > 0) {
            throw parentOrganizationDisabled();
        }
    }

    /**
     * 校验请求中的角色列表。
     * 角色必须属于当前租户或是平台内置角色，并且不能重复。
     */
    /**
     * 过滤用户可读取的组织，同时保留构建树路径所需的祖先节点
     */
    private List<Organization> filterReadableOrganizations(
            CurrentUser currentUser,
            List<Organization> organizations
    ) {
        Map<Long, Organization> organizationsById = new HashMap<>();
        Set<Long> visibleOrganizationIds = new HashSet<>();
        for (Organization organization : organizations) {
            organizationsById.put(organization.getId(), organization);
            if (permissionClient.isAllowed(currentUser, "organization:read", organization.getId())) {
                visibleOrganizationIds.add(organization.getId());
            }
        }

        // 授权节点的祖先只用于维持树结构，不会带出未授权兄弟节点
        Set<Long> nodesToVisit = new HashSet<>(visibleOrganizationIds);
        for (Long organizationId : nodesToVisit) {
            Organization current = organizationsById.get(organizationId);
            while (current != null && current.getParentId() != null) {
                visibleOrganizationIds.add(current.getParentId());
                current = organizationsById.get(current.getParentId());
            }
        }
        return organizations.stream()
                .filter(organization -> visibleOrganizationIds.contains(organization.getId()))
                .toList();
    }

    /**
     * 使用新角色列表替换成员旧角色。
     * 删除和插入在同一事务内完成，避免保留过期授权。
     */
    /**
     * 转换成员关系为接口响应。
     * 查询当前角色列表，避免返回请求中已失效的输入数据。
     */
    private OrganizationMembershipResponse toMembershipResponse(OrganizationUserMembership membership) {
        return new OrganizationMembershipResponse(
                membership.getId(),
                membership.getOrganizationId(),
                membership.getUserId(),
                membership.getStatus()
        );
    }

    /**
     * 在当前业务事务内记录待投递事件。
     * 事件发布器稍后读取 PENDING 记录并投递给权限服务。
     */
    private void recordEvent(
            long tenantId,
            long actorUserId,
            String eventType,
            String aggregateType,
            long aggregateId,
            String changeType
    ) {
        // 事件载荷只包含关系同步所需的最小标识，避免混入账号敏感信息
        String payload = "{\"aggregateId\":" + aggregateId + ",\"changeType\":\"" + changeType + "\"}";
        outboxEventRepository.create(
                UUID.randomUUID().toString(), tenantId, eventType, aggregateType, aggregateId, payload
        );
        recordAuditEvent(tenantId, actorUserId, changeType, aggregateType, aggregateId, null);
    }

    /**
     * 记录成员关系变化的完整投影事件。
     * 载荷仅包含权限中心重建关系元组所需的用户、组织和角色 ID。
     */
    private void recordMembershipEvent(
            long tenantId,
            long actorUserId,
            OrganizationUserMembership membership,
            List<Long> roleIds
    ) {
        String roleIdJson = roleIds.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        String payload = "{\"userId\":" + membership.getUserId()
                + ",\"organizationId\":" + membership.getOrganizationId()
                + ",\"active\":" + "ACTIVE".equals(membership.getStatus())
                + ",\"roleIds\":[" + roleIdJson + "]}";
        outboxEventRepository.create(
                UUID.randomUUID().toString(), tenantId, "membership.changed", "organization_user_membership",
                membership.getId(), payload
        );
        recordAuditEvent(
                tenantId,
                actorUserId,
                "MEMBERSHIP_CHANGED",
                "organization_user_membership",
                membership.getId(),
                null
        );
    }

    /** 记录与组织业务变更同事务提交的统一审计 Outbox。 */
    private void recordAuditEvent(
            long tenantId,
            Long actorUserId,
            String action,
            String resourceType,
            long resourceId,
            String requestId
    ) {
        String eventId = UUID.randomUUID().toString();
        AuditCreatedEvent event = new AuditCreatedEvent(
                eventId, tenantId, actorUserId, "cargo-organization-service", action,
                resourceType.toUpperCase(), String.valueOf(resourceId), requestId, "SUCCESS"
        );
        try {
            outboxEventRepository.create(
                    eventId,
                    tenantId,
                    "audit.created",
                    "audit",
                    resourceId,
                    objectMapper.writeValueAsString(event)
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("组织审计事件序列化失败", exception);
        }
    }

    /**
     * 发布组织状态子树事件，供权限和认证服务同步撤销关系与会话
     */
    private void recordOrganizationStatusEvent(Organization changedOrganization) {
        // 查询当前租户下的全部组织
        List<Organization> tenantOrganizations = organizationRepository.findAllByTenantId(
                changedOrganization.getTenantId()
        );
        // 找出当前组织及其子组织
        List<Organization> subtree = tenantOrganizations.stream()
                .filter(organization -> organization.getPath().startsWith(changedOrganization.getPath()))
                .toList();
        // 将所有组织ID作为key，建立索引。用于后续判断节点是否有效时快速查看父级是否启用
        Map<Long, Organization> organizationsById = new HashMap<>();
        for (Organization organization : tenantOrganizations) {
            organizationsById.put(organization.getId(), organization);
        }
        // 用于记录状态变化后仍然有效的“用户—组织—角色”关系
        List<Map<String, Object>> effectiveMemberships = new ArrayList<>();
        // 本次组织状态变化波及的用户Id
        Set<Long> affectedUserIds = new HashSet<>();
        for (Organization organization : subtree) {
            // 查询该组织下当前处于“启用”状态的成员关联关系
            List<OrganizationUserMembership> memberships = membershipRepository.findActiveByOrganizationId(organization.getId());
            for (OrganizationUserMembership membership : memberships) {
                // 收集受影响的用户 ID（只要在这个子树树形节点下的成员，都会被标记为受影响）
                affectedUserIds.add(membership.getUserId());
                // 状态变化后仍然有效的“用户—组织—角色”关系
                if (isEffectivelyActive(organization, organizationsById)) {
                    effectiveMemberships.add(Map.of(
                            "userId", membership.getUserId(),
                            "organizationId", organization.getId(),
                            "roleIds", List.of()
                    ));
                }
            }
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("rootOrganizationId", changedOrganization.getId());
        payload.put("status", changedOrganization.getStatus());
        payload.put("organizationIds", subtree.stream().map(Organization::getId).toList());
        payload.put("userIds", "DISABLED".equals(changedOrganization.getStatus()) ? affectedUserIds : Set.of());
        payload.put("memberships", effectiveMemberships);
        try {
            outboxEventRepository.create(
                    UUID.randomUUID().toString(),
                    changedOrganization.getTenantId(),
                    "organization.status.changed",
                    "organization",
                    changedOrganization.getId(),
                    objectMapper.writeValueAsString(payload)
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("组织状态事件序列化失败", exception);
        }
    }

    /**
     * 判断组织自身及全部祖先是否都处于启用状态
     */
    private boolean isEffectivelyActive(
            Organization organization,
            Map<Long, Organization> organizationsById
    ) {
        Organization current = organization;
        while (current != null) {
            if (!"ACTIVE".equals(current.getStatus())) {
                return false;
            }
            current = current.getParentId() == null ? null : organizationsById.get(current.getParentId());
        }
        return true;
    }

    /**
     * 创建组织不存在异常。
     * 不区分不存在和跨租户，避免泄露其他租户数据。
     */
    private BusinessException organizationNotFound() {
        return new BusinessException("ORGANIZATION_NOT_FOUND", "组织不存在", HttpStatus.NOT_FOUND);
    }

    /**
     * 创建父组织已停用异常。
     * 禁止在停用组织下继续扩展组织树。
     */
    private BusinessException parentOrganizationDisabled() {
        return new BusinessException("PARENT_ORGANIZATION_DISABLED", "父组织已停用", HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /**
     * 创建组织类型不合法异常。
     * 仅允许产品定义的四类组织节点。
     */
    private BusinessException invalidOrganizationType() {
        return new BusinessException("INVALID_ORGANIZATION_TYPE", "组织类型不合法", HttpStatus.BAD_REQUEST);
    }

    /**
     * 创建组织层级不合法异常
     */
    private BusinessException invalidOrganizationHierarchy() {
        return new BusinessException(
                "INVALID_ORGANIZATION_HIERARCHY",
                "组织层级必须为集团、区域、子公司、门店的顺序",
                HttpStatus.UNPROCESSABLE_ENTITY
        );
    }

    /**
     * 创建同级组织名称重复异常。
     * 同一租户和父组织下不能存在同名节点。
     */
    private BusinessException organizationNameExists() {
        return new BusinessException("ORGANIZATION_NAME_EXISTS", "同级组织名称已存在", HttpStatus.CONFLICT);
    }

    /**
     * 创建组织状态不合法异常。
     * 阻止写入未定义的状态值。
     */
    private BusinessException invalidOrganizationStatus() {
        return new BusinessException("INVALID_ORGANIZATION_STATUS", "组织状态不合法", HttpStatus.BAD_REQUEST);
    }

    /**
     * 创建成员状态不合法异常。
     * 阻止写入未定义的成员状态值。
     */
    private BusinessException invalidMemberStatus() {
        return new BusinessException("INVALID_MEMBER_STATUS", "成员状态不合法", HttpStatus.BAD_REQUEST);
    }

    /**
     * 创建乐观锁冲突异常。
     * 客户端需要读取最新数据后重新提交修改。
     */
    private BusinessException versionConflict() {
        return new BusinessException("VERSION_CONFLICT", "数据已被其他请求修改，请刷新后重试", HttpStatus.CONFLICT);
    }

    /**
     * 创建组织删除前置条件异常。
     * 有下级组织或有效成员时不能删除节点。
     */
    private BusinessException organizationDeleteConflict() {
        return new BusinessException("ORGANIZATION_DELETE_CONFLICT", "组织存在下级节点或有效成员，不能删除", HttpStatus.CONFLICT);
    }

    /**
     * 创建组织移动成环异常。
     * 不允许将节点移动到自身或其后代下。
     */
    private BusinessException organizationMoveCycle() {
        return new BusinessException("ORGANIZATION_MOVE_CYCLE", "不能将组织移动到自身或其下级组织", HttpStatus.CONFLICT);
    }

    /**
     * 创建分页参数不合法异常。
     * 防止错误页码和过大的单页查询。
     */
    private BusinessException invalidPagination() {
        return new BusinessException("INVALID_PAGINATION", "分页参数不合法", HttpStatus.BAD_REQUEST);
    }

    /**
     * 创建成员重复异常。
     * 同一用户在同一组织中只能有一条成员关系。
     */
    private BusinessException memberAlreadyExists() {
        return new BusinessException("MEMBER_ALREADY_EXISTS", "用户已是该组织成员", HttpStatus.CONFLICT);
    }

    /**
     * 创建成员不存在异常。
     * 当前成员关系已被删除或从未创建。
     */
    private BusinessException memberNotFound() {
        return new BusinessException("MEMBER_NOT_FOUND", "成员不存在", HttpStatus.NOT_FOUND);
    }

    /**
     * 创建角色不可用异常。
     * 不允许为当前租户分配其他租户的角色。
     */
    private BusinessException roleNotAvailable() {
        return new BusinessException("ROLE_NOT_AVAILABLE", "角色不存在或不属于当前租户", HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /**
     * 创建重复角色异常。
     * 同一成员不能在同一组织内重复分配相同角色。
     */
    private BusinessException duplicateRoles() {
        return new BusinessException("DUPLICATE_ROLE", "角色列表存在重复项", HttpStatus.BAD_REQUEST);
    }
}
