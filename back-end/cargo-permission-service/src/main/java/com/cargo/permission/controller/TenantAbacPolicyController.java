package com.cargo.permission.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.common.observability.AuditOperation;
import com.cargo.common.security.RbacRequirePermission;
import com.cargo.common.security.RbacAuthorizationContext;
import com.cargo.permission.dto.AbacPackageDocument;
import com.cargo.permission.dto.AuditContext;
import com.cargo.permission.dto.SchemaScanResponse;
import com.cargo.permission.dto.SchemaSnapshotSummaryResponse;
import com.cargo.permission.dto.TenantSensitiveFieldDocument;
import com.cargo.permission.service.PermissionConfigurationService;
import com.cargo.permission.service.SchemaScanService;
import com.cargo.permission.token.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户 ABAC 权限包 HTTP 接口
 *
 * 以结构化行规则、列规则和唯一主体绑定替代旧租户 JSON 快照
 */
@RestController
@RequestMapping("/api/v1/abac/packages")
public class TenantAbacPolicyController {
    private final PermissionConfigurationService service;
    private final SchemaScanService schemaScanService;

    /** 创建租户 ABAC 权限包控制器 */
    public TenantAbacPolicyController(
            PermissionConfigurationService service,
            SchemaScanService schemaScanService
    ) {
        this.service = service;
        this.schemaScanService = schemaScanService;
    }

    /** 查询当前租户全部 ABAC 权限包 */
    @GetMapping
    @RbacRequirePermission("permission:admin")
    @AuditOperation(action = "ABAC_PACKAGE_LIST_VIEWED", resourceType = "abac_package")
    public ApiResponse<List<AbacPackageDocument>> list(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        CurrentUser user = currentUser();
        return ApiResponse.success(
                service.getPackages(user.tenantId()),
                resolve(requestId)
        );
    }

    /** 查询可供当前租户 ABAC 权限包引用的平台已确认快照 */
    @GetMapping("/schema-snapshots")
    @RbacRequirePermission("permission:admin")
    @AuditOperation(action = "SCHEMA_SNAPSHOT_HISTORY_VIEWED", resourceType = "schema_scan")
    public ApiResponse<List<SchemaSnapshotSummaryResponse>> listSnapshots(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        CurrentUser user = currentUser();
        String resolvedRequestId = resolve(requestId);
        AuditContext auditContext = new AuditContext(
                user.tenantId(),
                user.userId(),
                resolvedRequestId
        );
        return ApiResponse.success(
                schemaScanService.listSnapshots(50, auditContext),
                resolvedRequestId
        );
    }

    /** 读取已确认快照的表级行、列规则可见性，供租户权限包表单筛选实体。 */
    @GetMapping("/schema-snapshots/{snapshotId}")
    @RbacRequirePermission("permission:admin")
    @AuditOperation(
            action = "SCHEMA_SNAPSHOT_VIEWED",
            resourceType = "schema_scan",
            resourceIdVariable = "snapshotId"
    )
    public ApiResponse<SchemaScanResponse> getSnapshot(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable String snapshotId
    ) {
        CurrentUser user = currentUser();
        String resolvedRequestId = resolve(requestId);
        AuditContext auditContext = new AuditContext(
                user.tenantId(),
                user.userId(),
                resolvedRequestId
        );
        return ApiResponse.success(
                schemaScanService.get(snapshotId, auditContext),
                resolvedRequestId
        );
    }

    /** 读取租户最新敏感字段版本；尚未保存时返回平台最新配置的可编辑副本 */
    @GetMapping("/sensitive-fields")
    @RbacRequirePermission("permission:admin")
    @AuditOperation(action = "TENANT_SENSITIVE_FIELDS_VIEWED", resourceType = "abac_sensitive_field")
    public ApiResponse<TenantSensitiveFieldDocument> sensitiveFields(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        CurrentUser user = currentUser();
        return ApiResponse.success(
                service.getSensitiveFields(user.tenantId()),
                resolve(requestId)
        );
    }

    /** 手动拉取业务建模器最新实体结构；同版本不覆盖当前租户配置。 */
    @PostMapping("/sensitive-fields/pull")
    @RbacRequirePermission("permission:admin")
    @AuditOperation(action = "TENANT_SENSITIVE_FIELDS_PULLED", resourceType = "abac_sensitive_field")
    public ApiResponse<TenantSensitiveFieldDocument> pullSensitiveFields(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId
    ) {
        CurrentUser user = currentUser();
        return ApiResponse.success(
                service.pullLatestPlatformSensitiveFields(user.tenantId()),
                resolve(requestId)
        );
    }

    /** 保存一份租户独立敏感字段快照 */
    @PutMapping("/sensitive-fields")
    @RbacRequirePermission("permission:admin")
    @AuditOperation(action = "TENANT_SENSITIVE_FIELDS_SAVED", resourceType = "abac_sensitive_field")
    public ApiResponse<TenantSensitiveFieldDocument> saveSensitiveFields(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody TenantSensitiveFieldDocument request
    ) {
        CurrentUser user = currentUser();
        return ApiResponse.success(
                service.saveSensitiveFields(user.tenantId(), user.userId(), request),
                resolve(requestId)
        );
    }

    /** 创建或更新完整 ABAC 权限包 */
    @PostMapping
    @RbacRequirePermission("permission:admin")
    @AuditOperation(action = "ABAC_PACKAGE_SAVED", resourceType = "abac_package")
    public ApiResponse<AbacPackageDocument> save(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody AbacPackageDocument request
    ) {
        CurrentUser user = currentUser();
        return ApiResponse.success(
                service.savePackage(user.tenantId(), request),
                resolve(requestId)
        );
    }

    /** 删除当前租户 ABAC 权限包 */
    @DeleteMapping("/{packageId}")
    @RbacRequirePermission("permission:admin")
    @AuditOperation(
            action = "ABAC_PACKAGE_DELETED",
            resourceType = "abac_package",
            resourceIdVariable = "packageId"
    )
    public ApiResponse<Void> delete(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @PathVariable long packageId
    ) {
        CurrentUser user = currentUser();
        service.deletePackage(user.tenantId(), packageId);
        return ApiResponse.success(null, resolve(requestId));
    }

    /** 解析请求追踪 ID */
    private String resolve(String requestId) {
        return requestId == null || requestId.isBlank()
                ? UUID.randomUUID().toString()
                : requestId;
    }

    /** 读取 RBAC 切面已完成认证和授权的后台用户 */
    private CurrentUser currentUser() {
        return RbacAuthorizationContext.requirePrincipal(CurrentUser.class);
    }
}
