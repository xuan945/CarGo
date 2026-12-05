package com.cargo.permission.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.permission.casbin.CasbinPolicyReloader;
import com.cargo.permission.dto.CreateRoleRequest;
import com.cargo.permission.dto.UpdateRoleRequest;
import com.cargo.permission.dto.SaveRolePoliciesRequest;
import com.cargo.permission.dto.PermissionRuleRequest;
import com.cargo.permission.dto.AuditContext;
import com.cargo.permission.entity.PermissionRole;
import com.cargo.permission.repository.PermissionRoleRepository;
import com.cargo.permission.repository.PermissionConfigurationRepository;
import com.cargo.permission.service.RoleService;
import com.cargo.permission.service.PermissionAuditOperations;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 权限角色管理业务实现。
 *
 * 管理租户自定义角色的生命周期；平台内置角色仅可读取，不能被租户修改或删除。
 * 策略规则不在这里直接拼接，后续由专门的策略配置接口写入 Casbin。
 */
@Service
public class RoleServiceImpl implements RoleService {
    private final PermissionRoleRepository permissionRoleRepository;
    private final PermissionConfigurationRepository configurationRepository;
    private final CasbinPolicyReloader casbinPolicyReloader;
    private final PermissionAuditOperations permissionAuditService;

    /**
     * 创建角色业务服务。
     * Spring 注入权限中心角色仓储。
     */
    public RoleServiceImpl(
            PermissionRoleRepository permissionRoleRepository,
            PermissionConfigurationRepository configurationRepository,
            CasbinPolicyReloader casbinPolicyReloader,
            PermissionAuditOperations permissionAuditService
    ) {
        this.permissionRoleRepository = permissionRoleRepository;
        this.configurationRepository = configurationRepository;
        this.casbinPolicyReloader = casbinPolicyReloader;
        this.permissionAuditService = permissionAuditService;
    }

    /**
     * 查询租户可见的内置和自定义角色。
     * 不返回已逻辑删除角色。
     */
    @Override
    public List<PermissionRole> getRoles(long tenantId) {
        return permissionRoleRepository.findAvailableByTenantId(tenantId);
    }

    /**
     * 校验角色列表是否全部可分配给指定租户
     */
    @Override
    public boolean areRolesAssignable(long tenantId, List<Long> roleIds) {
        if (roleIds == null || roleIds.isEmpty() || Set.copyOf(roleIds).size() != roleIds.size()) {
            return false;
        }
        for (Long roleId : roleIds) {
            PermissionRole role = permissionRoleRepository.findByIdForTenant(roleId, tenantId).orElse(null);
            if (role == null || !"ACTIVE".equals(role.getStatus())) {
                return false;
            }
        }
        return true;
    }

    /**
     * 返回平台维护的租户超级管理员角色主键
     */
    @Override
    public long getPlatformTenantSuperAdministratorRoleId() {
        return permissionRoleRepository.findActivePlatformRoleByCode("TENANT_SUPER_ADMIN")
                .orElseThrow(() -> new BusinessException(
                        "PLATFORM_ROLE_NOT_FOUND",
                        "平台级租户管理员角色未配置",
                        HttpStatus.CONFLICT
                ))
                .getId();
    }

    /**
     * 创建当前租户的自定义角色。
     * 角色编码在当前租户内唯一且创建后不可修改。
     */
    @Override
    @Transactional
    public PermissionRole createRole(
            long tenantId,
            CreateRoleRequest request,
            AuditContext auditContext
    ) {
        // 统一保存规范化后的枚举和文本值
        PermissionRole role = new PermissionRole(
                0L, tenantId, request.code().trim(), request.name().trim(), request.description(),
                "TENANT", false, "ACTIVE", 0L
        );
        try {
            permissionRoleRepository.create(role);
        } catch (DuplicateKeyException exception) {
            throw roleCodeExists();
        }
        permissionAuditService.recordSuccess(
                auditContext,
                "ROLE_CREATED",
                "role",
                String.valueOf(role.getId())
        );
        return role;
    }

    /**
     * 修改当前租户的自定义角色。
     * 使用版本号避免并发覆盖，内置角色不允许修改。
     */
    @Override
    @Transactional
    public PermissionRole updateRole(
            long tenantId,
            long roleId,
            UpdateRoleRequest request,
            AuditContext auditContext
    ) {
        // 读取角色并先验证归属、内置属性和请求版本
        PermissionRole role = requireCustomRole(tenantId, roleId);
        if (role.getVersion() != request.version()) {
            throw versionConflict();
        }

        // null 表示保持原字段，避免无法区分空更新和不更新
        role.setName(request.name() == null ? role.getName() : request.name().trim());
        role.setDescription(request.description() == null ? role.getDescription() : request.description());
        role.setScopeType("TENANT");
        role.setStatus(request.status() == null ? role.getStatus() : normalizeStatus(request.status()));
        int affectedRows = permissionRoleRepository.update(role, request.version());
        if (affectedRows != 1) {
            throw versionConflict();
        }
        role.setVersion(role.getVersion() + 1);
        permissionAuditService.recordSuccess(
                auditContext,
                "ROLE_UPDATED",
                "role",
                String.valueOf(roleId)
        );
        casbinPolicyReloader.reloadAfterCommit();
        return role;
    }

    /**
     * 逻辑删除未被策略使用的自定义角色。
     * 内置角色始终拒绝删除。
     */
    @Override
    @Transactional
    public void deleteRole(
            long tenantId,
            long roleId,
            long version,
            AuditContext auditContext
    ) {
        // 先验证角色类型和版本，再执行一次带条件的逻辑删除
        PermissionRole role = requireCustomRole(tenantId, roleId);
        if (role.getVersion() != version) {
            throw versionConflict();
        }
        if (configurationRepository.countRoleBindings(tenantId, roleId) > 0) {
            throw roleStillAssigned();
        }
        int affectedRows = permissionRoleRepository.logicalDelete(roleId, tenantId, version);
        if (affectedRows != 1) {
            throw versionConflict();
        }
        permissionAuditService.recordSuccess(
                auditContext,
                "ROLE_DELETED",
                "role",
                String.valueOf(roleId)
        );
        casbinPolicyReloader.reloadAfterCommit();
    }

    /**
     * 使用受控规则列表覆盖一个自定义角色的 Casbin 策略。
     * 每次保存都会递增角色版本，让客户端和权限缓存感知策略变更。
     */
    @Override
    @Transactional
    public void saveRolePolicies(
            long tenantId,
            long roleId,
            SaveRolePoliciesRequest request,
            AuditContext auditContext
    ) {
        // 内置角色策略只能由平台初始化流程维护
        PermissionRole role = requireCustomRole(tenantId, roleId);
        if (role.getVersion() != request.version()) {
            throw versionConflict();
        }

        List<PermissionRuleRequest> rules = request.rules() == null ? List.of() : request.rules();
        List<PermissionRuleRequest> normalizedRules = rules.stream()
                .map(this::normalizeRule)
                .toList();
        // 完整覆盖避免旧策略残留造成越权
        configurationRepository.deleteRolePermissions(tenantId, roleId);
        for (PermissionRuleRequest normalizedRule : normalizedRules) {
            int inserted = configurationRepository.insertRolePermission(
                    tenantId,
                    roleId,
                    normalizedRule.resourceType(),
                    normalizedRule.action()
            );
            if (inserted != 1) {
                throw invalidCatalogPolicy();
            }
        }
        int affectedRows = permissionRoleRepository.increaseVersion(roleId, tenantId, request.version());
        if (affectedRows != 1) {
            throw versionConflict();
        }
        long updatedVersion = request.version() + 1;
        permissionAuditService.recordSuccess(
                auditContext,
                "ROLE_POLICIES_UPDATED",
                "role",
                String.valueOf(roleId)
        );
        permissionAuditService.recordPolicyChanged(tenantId, roleId, updatedVersion);
        casbinPolicyReloader.reloadAfterCommit();
    }

    /**
     * 规范化一条受控权限规则。
     * 拒绝空白值和未定义范围，防止将任意表达式写入策略表。
     */
    private PermissionRuleRequest normalizeRule(PermissionRuleRequest rule) {
        String resourceType = rule.resourceType().trim().toLowerCase();
        int separator = rule.action().indexOf(':');
        String action = separator < 0 ? rule.action() : rule.action().substring(separator + 1);
        return new PermissionRuleRequest(resourceType, action.trim().toUpperCase(), "TENANT");
    }

    /**
     * 读取当前租户的自定义角色。
     * 平台内置角色不允许作为租户可修改对象返回。
     */
    private PermissionRole requireCustomRole(long tenantId, long roleId) {
        PermissionRole role = permissionRoleRepository.findByIdForTenant(roleId, tenantId)
                .orElseThrow(this::roleNotFound);
        if (role.isBuiltin() || role.getTenantId() == null) {
            throw builtinRoleReadOnly();
        }
        return role;
    }

    /**
     * 规范化角色数据范围类型。
     * 只允许租户级和组织级两种预定义范围。
     */
    private String normalizeScopeType(String value) {
        String scopeType = value.trim().toUpperCase();
        if (!Set.of("TENANT", "ORGANIZATION").contains(scopeType)) {
            throw invalidScopeType();
        }
        return scopeType;
    }

    /**
     * 规范化角色状态。
     * 角色只能启用或停用。
     */
    private String normalizeStatus(String value) {
        String status = value.trim().toUpperCase();
        if (!Set.of("ACTIVE", "DISABLED").contains(status)) {
            throw invalidRoleStatus();
        }
        return status;
    }

    /** 创建角色编码冲突异常。 */
    private BusinessException roleCodeExists() {
        return new BusinessException(
                "ROLE_CODE_EXISTS",
                "角色编码已存在",
                HttpStatus.CONFLICT
        );
    }

    /** 创建角色不存在异常。 */
    private BusinessException roleNotFound() {
        return new BusinessException(
                "ROLE_NOT_FOUND",
                "角色不存在",
                HttpStatus.NOT_FOUND
        );
    }

    /** 创建内置角色只读异常。 */
    private BusinessException builtinRoleReadOnly() {
        return new BusinessException(
                "BUILTIN_ROLE_READ_ONLY",
                "平台内置角色不能修改或删除",
                HttpStatus.FORBIDDEN
        );
    }

    /** 创建范围类型不合法异常。 */
    private BusinessException invalidScopeType() {
        return new BusinessException(
                "INVALID_SCOPE_TYPE",
                "角色范围类型不合法",
                HttpStatus.BAD_REQUEST
        );
    }

    /** 创建角色状态不合法异常。 */
    private BusinessException invalidRoleStatus() {
        return new BusinessException(
                "INVALID_ROLE_STATUS",
                "角色状态不合法",
                HttpStatus.BAD_REQUEST
        );
    }

    /** 创建乐观锁冲突异常。 */
    private BusinessException versionConflict() {
        return new BusinessException(
                "VERSION_CONFLICT",
                "数据已被其他请求修改，请刷新后重试",
                HttpStatus.CONFLICT
        );
    }

    /** 创建策略范围不合法异常。 */
    private BusinessException invalidPolicyScope() {
        return new BusinessException(
                "INVALID_POLICY_SCOPE",
                "策略范围只能是TENANT或组织ID",
                HttpStatus.BAD_REQUEST
        );
    }

    /** 创建目录策略引用不合法异常。 */
    private BusinessException invalidCatalogPolicy() {
        return new BusinessException(
                "INVALID_CATALOG_POLICY",
                "权限点或数据范围不属于当前已发布资源目录",
                HttpStatus.BAD_REQUEST
        );
    }
    /**
     * 创建角色仍有成员绑定异常
     */
    private BusinessException roleStillAssigned() {
        return new BusinessException(
                "ROLE_STILL_ASSIGNED",
                "角色仍有有效成员绑定，不能删除",
                HttpStatus.CONFLICT
        );
    }
}
