package com.cargo.permission.controller;

import com.cargo.common.api.ApiResponse;
import com.cargo.permission.dto.PermissionModelDocument;
import com.cargo.permission.dto.CreatePlatformRoleRequest;
import com.cargo.permission.dto.UpdatePlatformRoleRequest;
import com.cargo.permission.dto.AuditContext;
import com.cargo.permission.dto.SchemaScanResponse;
import com.cargo.permission.dto.SaveSchemaSnapshotRequest;
import com.cargo.permission.dto.SchemaSnapshotSummaryResponse;
import com.cargo.permission.service.PermissionConfigurationService;
import com.cargo.permission.service.PermissionGuard;
import com.cargo.permission.service.SchemaScanService;
import com.cargo.permission.entity.PermissionRole;
import com.cargo.permission.token.AccessTokenVerifier;
import com.cargo.permission.token.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 新版平台业务建模器 HTTP 接口
 *
 * 仅平台超级管理员可读写规范化模型，不再暴露草稿、发布和回滚接口
 */
@RestController
@RequestMapping("/api/v1/modeler")
public class CatalogModelerController {
    private final PermissionConfigurationService service;
    private final AccessTokenVerifier verifier;
    private final PermissionGuard guard;
    private final SchemaScanService schemaScanService;

    /** 创建包含平台角色模板查询能力的业务建模器控制器 */
    public CatalogModelerController(PermissionConfigurationService service, AccessTokenVerifier verifier,
                                    PermissionGuard guard, SchemaScanService schemaScanService) {
        this.service=service; this.verifier=verifier; this.guard=guard; this.schemaScanService=schemaScanService;
    }

    /** 查询不可由租户编辑的平台角色模板 */
    @GetMapping("/platform-roles")
    public ApiResponse<List<PermissionRole>> getPlatformRoles(@RequestHeader("Authorization") String authorization,
                                                              @RequestHeader(value="X-Request-Id",required=false) String requestId) {
        requirePlatform(authorization);
        return ApiResponse.success(service.getPlatformRoles(),resolveRequestId(requestId));
    }

    /** 创建一个创建后不可修改和删除的平台角色模板 */
    @PostMapping("/platform-roles")
    public ApiResponse<PermissionRole> createPlatformRole(@RequestHeader("Authorization") String authorization,
                                                          @RequestHeader(value="X-Request-Id",required=false) String requestId,
                                                          @Valid @RequestBody CreatePlatformRoleRequest request) {
        requirePlatform(authorization);
        PermissionRole role=service.createPlatformRole(request);
        return ApiResponse.success(role,resolveRequestId(requestId));
    }

    /** 编辑平台角色模板，角色编码保持不变。 */
    @PutMapping("/platform-roles/{roleId}")
    public ApiResponse<PermissionRole> updatePlatformRole(@RequestHeader("Authorization") String authorization,
                                                           @RequestHeader(value="X-Request-Id",required=false) String requestId,
                                                           @PathVariable long roleId,
                                                           @Valid @RequestBody UpdatePlatformRoleRequest request) {
        requirePlatform(authorization);
        return ApiResponse.success(service.updatePlatformRole(roleId, request), resolveRequestId(requestId));
    }

    /** 获取当前平台业务模型 */
    @GetMapping("/catalog")
    public ApiResponse<PermissionModelDocument> getModel(@RequestHeader("Authorization") String authorization,
                                                         @RequestHeader(value="X-Request-Id",required=false) String requestId) {
        requirePlatform(authorization);
        return ApiResponse.success(service.getModel(), resolveRequestId(requestId));
    }

    /** 原子替换当前平台业务模型 */
    @PutMapping("/catalog")
    public ApiResponse<PermissionModelDocument> replaceModel(@RequestHeader("Authorization") String authorization,
                                                             @RequestHeader(value="X-Request-Id",required=false) String requestId,
                                                             @Valid @RequestBody PermissionModelDocument request) {
        requirePlatform(authorization);
        return ApiResponse.success(service.replaceModel(request), resolveRequestId(requestId));
    }

    /** 扫描当前数据库的全部表名和字段名，结果暂存内存供前端编辑 */
    @PostMapping("/schema-scans")
    public ApiResponse<SchemaScanResponse> scan(@RequestHeader("Authorization") String authorization,
                                                @RequestHeader(value="X-Request-Id",required=false) String requestId) {
        CurrentUser user=requirePlatform(authorization); String id=resolveRequestId(requestId);
        return ApiResponse.success(schemaScanService.scan(new AuditContext(user.tenantId(),user.userId(),id)),id);
    }

    /** 查询已确认保存的历史快照，不返回临时扫描结果。 */
    @GetMapping("/schema-scans")
    public ApiResponse<List<SchemaSnapshotSummaryResponse>> listScans(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader(value="X-Request-Id",required=false) String requestId,
            @org.springframework.web.bind.annotation.RequestParam(value="limit", defaultValue="50") int limit
    ) {
        CurrentUser user=requirePlatform(authorization); String id=resolveRequestId(requestId);
        return ApiResponse.success(schemaScanService.listSnapshots(limit,new AuditContext(user.tenantId(),user.userId(),id)),id);
    }

    /** 确认前端编辑后的敏感级别，并将字段快照保存到数据库 */
    @PostMapping("/schema-scans/{scanId}/confirm")
    public ApiResponse<SchemaScanResponse> confirmScan(@RequestHeader("Authorization") String authorization,
                                                        @RequestHeader(value="X-Request-Id",required=false) String requestId,
                                                        @PathVariable String scanId,
                                                        @Valid @RequestBody SaveSchemaSnapshotRequest request) {
        CurrentUser user=requirePlatform(authorization); String id=resolveRequestId(requestId);
        return ApiResponse.success(schemaScanService.confirm(scanId,request,new AuditContext(user.tenantId(),user.userId(),id)),id);
    }

    /** 查询临时扫描结果或已确认的字段快照 */
    @GetMapping("/schema-scans/{scanId}")
    public ApiResponse<SchemaScanResponse> getScan(@RequestHeader("Authorization") String authorization,
                                                   @RequestHeader(value="X-Request-Id",required=false) String requestId,
                                                   @PathVariable String scanId) {
        CurrentUser user=requirePlatform(authorization); String id=resolveRequestId(requestId);
        return ApiResponse.success(schemaScanService.get(scanId,new AuditContext(user.tenantId(),user.userId(),id)),id);
    }

    /** 校验平台超级管理员固定边界 */
    private CurrentUser requirePlatform(String authorization) {
        CurrentUser user=verifier.verify(authorization);
        guard.requirePlatformSuperAdmin(user);
        return user;
    }

    /** 解析请求追踪 ID */
    private String resolveRequestId(String requestId) { return requestId==null||requestId.isBlank()?UUID.randomUUID().toString():requestId; }
}
