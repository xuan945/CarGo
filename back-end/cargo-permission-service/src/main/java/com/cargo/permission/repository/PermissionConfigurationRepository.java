package com.cargo.permission.repository;

import com.cargo.permission.dto.AbacResolveResponse;
import com.cargo.permission.dto.PermissionModelDocument;
import com.cargo.permission.dto.RoleBindingResponse;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 新版 RBAC、ABAC 与业务建模器持久化边界 */
@Mapper
public interface PermissionConfigurationRepository {
    @Select("SELECT action_code actionCode,name,description,status FROM permission_action ORDER BY id")
    List<PermissionModelDocument.Action> findActions();

    @Select("SELECT resource_type resourceType,name,owner_service ownerService,description,abac_protected abacProtected,status FROM permission_resource ORDER BY id")
    List<ResourceRow> findResources();

    @Select("SELECT resource_type resourceType,action_code actionCode FROM permission_resource_action ORDER BY resource_type,action_code")
    List<ResourceActionRow> findResourceActions();

    @Select("SELECT id,resource_type resourceType,owner_service ownerService,schema_name schemaName,table_name tableName,primary_key_field primaryKeyField,tenant_field tenantField,organization_field organizationField,user_fields_json userFieldsJson,tenant_visible tenantVisible,status FROM permission_abac_entity ORDER BY id")
    List<EntityRow> findEntities();

    @Select("SELECT id,entity_id entityId,field_name fieldName,data_type dataType,column_comment columnComment,primary_key_flag primaryKey,indexed_flag indexed,sensitive_flag AS `sensitive`,default_mask_strategy defaultMaskStrategy,tenant_visible tenantVisible FROM permission_abac_field ORDER BY entity_id,id")
    List<FieldRow> findFields();

    @Select("SELECT id FROM permission_abac_entity WHERE tenant_visible=1 AND status='ACTIVE' ORDER BY id")
    List<Long> findVisibleEntityIds();

    @Delete("DELETE FROM permission_action")
    void deleteActions();

    @Delete("DELETE FROM permission_resource")
    void deleteResources();

    @Delete("DELETE FROM permission_abac_field")
    void deleteFields();

    @Delete("DELETE FROM permission_abac_entity")
    void deleteEntities();

    @Delete("DELETE FROM permission_resource_action")
    void deleteResourceActions();

    @Update("UPDATE permission_action SET status='DISABLED'") void disableActions();
    @Update("UPDATE permission_resource SET status='DISABLED'") void disableResources();
    @Update("UPDATE permission_abac_entity SET status='DISABLED',tenant_visible=0") void disableEntities();
    @Update("UPDATE permission_abac_field SET tenant_visible=0") void hideFields();

    @Insert("INSERT INTO permission_action(action_code,name,description,status) VALUES(#{actionCode},#{name},#{description},#{status}) ON DUPLICATE KEY UPDATE name=VALUES(name),description=VALUES(description),status=VALUES(status)")
    void insertAction(PermissionModelDocument.Action action);

    @Insert("INSERT INTO permission_resource(resource_type,name,owner_service,description,abac_protected,status) VALUES(#{resourceType},#{name},#{ownerService},#{description},#{abacProtected},#{status}) ON DUPLICATE KEY UPDATE name=VALUES(name),owner_service=VALUES(owner_service),description=VALUES(description),abac_protected=VALUES(abac_protected),status=VALUES(status)")
    void insertResource(PermissionModelDocument.Resource resource);

    @Insert("INSERT INTO permission_resource_action(resource_type,action_code) VALUES(#{resourceType},#{actionCode})")
    void insertResourceAction(@Param("resourceType") String resourceType, @Param("actionCode") String actionCode);

    @Insert("INSERT INTO permission_abac_entity(resource_type,owner_service,schema_name,table_name,primary_key_field,tenant_field,organization_field,user_fields_json,tenant_visible,status) VALUES(#{resourceType},#{ownerService},#{schemaName},#{tableName},#{primaryKeyField},#{tenantField},#{organizationField},#{userFieldsJson},#{tenantVisible},#{status}) ON DUPLICATE KEY UPDATE id=LAST_INSERT_ID(id),resource_type=VALUES(resource_type),owner_service=VALUES(owner_service),primary_key_field=VALUES(primary_key_field),tenant_field=VALUES(tenant_field),organization_field=VALUES(organization_field),user_fields_json=VALUES(user_fields_json),tenant_visible=VALUES(tenant_visible),status=VALUES(status)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insertEntity(EntityWrite row);

    @Insert("INSERT INTO permission_abac_field(entity_id,field_name,data_type,column_comment,primary_key_flag,indexed_flag,sensitive_flag,default_mask_strategy,tenant_visible) VALUES(#{entityId},#{fieldName},#{dataType},#{columnComment},#{primaryKey},#{indexed},#{sensitive},#{defaultMaskStrategy},#{tenantVisible}) ON DUPLICATE KEY UPDATE data_type=VALUES(data_type),column_comment=VALUES(column_comment),primary_key_flag=VALUES(primary_key_flag),indexed_flag=VALUES(indexed_flag),sensitive_flag=VALUES(sensitive_flag),default_mask_strategy=VALUES(default_mask_strategy),tenant_visible=VALUES(tenant_visible)")
    void insertField(FieldWrite row);

    @Select("SELECT COUNT(*) FROM tenant_role_binding b JOIN role_permission p ON p.tenant_id=b.tenant_id AND p.role_id=b.role_id JOIN role r ON r.id=b.role_id AND r.status='ACTIVE' AND r.deleted_at IS NULL WHERE b.tenant_id=#{tenantId} AND b.user_id=#{userId} AND b.status='ACTIVE' AND (b.organization_id=#{organizationId} OR b.organization_id=0) AND p.resource_type=#{resourceType} AND p.action_code=#{actionCode}")
    int countAllowed(@Param("tenantId") long tenantId, @Param("userId") long userId,
                     @Param("organizationId") long organizationId, @Param("resourceType") String resourceType,
                     @Param("actionCode") String actionCode);

    @Select("SELECT COUNT(*) FROM tenant_role_binding b JOIN role r ON r.id=b.role_id WHERE b.tenant_id=#{tenantId} AND b.user_id=#{userId} AND b.status='ACTIVE' AND r.code='TENANT_SUPER_ADMIN' AND r.status='ACTIVE' AND r.deleted_at IS NULL")
    int countTenantAdministrator(@Param("tenantId") long tenantId, @Param("userId") long userId);

    /** 平台超级管理员由系统平台角色的有效绑定判定，不向租户角色列表暴露。 */
    @Select("SELECT COUNT(*) FROM tenant_role_binding b JOIN role r ON r.id=b.role_id WHERE b.user_id=#{userId} AND b.status='ACTIVE' AND r.code='PLATFORM_SUPER_ADMIN' AND r.scope_level='PLATFORM' AND r.status='ACTIVE' AND r.deleted_at IS NULL")
    int countPlatformAdministrator(@Param("userId") long userId);

    @Select("SELECT id,user_id userId,organization_id organizationId,role_id roleId,status FROM tenant_role_binding WHERE tenant_id=#{tenantId} ORDER BY id")
    List<RoleBindingResponse> findRoleBindings(long tenantId);

    @Select("SELECT b.role_id roleId,b.organization_id organizationId,r.name roleName,r.scope_level scopeType FROM tenant_role_binding b JOIN role r ON r.id=b.role_id AND r.status='ACTIVE' AND r.deleted_at IS NULL WHERE b.tenant_id=#{tenantId} AND b.user_id=#{userId} AND b.status='ACTIVE' ORDER BY r.scope_level,r.name,b.organization_id")
    List<com.cargo.permission.dto.CurrentUserRoleResponse> findCurrentUserRoles(@Param("tenantId") long tenantId, @Param("userId") long userId);

    @Insert("INSERT INTO tenant_role_binding(tenant_id,user_id,organization_id,role_id,status) SELECT #{tenantId},#{userId},#{organizationId},r.id,'ACTIVE' FROM role r WHERE r.id=#{roleId} AND (r.tenant_id=#{tenantId} OR r.scope_level='PLATFORM') AND r.status='ACTIVE' AND r.deleted_at IS NULL")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertRoleBinding(BindingWrite row);

    @Delete("DELETE FROM tenant_role_binding WHERE id=#{id} AND tenant_id=#{tenantId}")
    int deleteRoleBinding(@Param("tenantId") long tenantId, @Param("id") long id);

    @Delete("DELETE FROM tenant_role_binding WHERE tenant_id=#{tenantId} AND user_id=#{userId} AND organization_id=#{organizationId}")
    void deleteUserOrganizationBindings(@Param("tenantId") long tenantId,@Param("userId") long userId,@Param("organizationId") long organizationId);

    @Delete("<script>DELETE FROM tenant_role_binding WHERE tenant_id=#{tenantId} AND organization_id IN <foreach item='id' collection='organizationIds' open='(' separator=',' close=')'>#{id}</foreach></script>")
    void deleteOrganizationBindings(@Param("tenantId") long tenantId,@Param("organizationIds") List<Long> organizationIds);

    @Insert("INSERT IGNORE INTO tenant_role_binding(tenant_id,user_id,organization_id,role_id,status) SELECT #{tenantId},#{userId},#{organizationId},r.id,'ACTIVE' FROM role r WHERE r.id=#{roleId} AND (r.tenant_id=#{tenantId} OR r.scope_level='PLATFORM') AND r.status='ACTIVE' AND r.deleted_at IS NULL")
    int insertProjectedBinding(@Param("tenantId") long tenantId,@Param("userId") long userId,@Param("organizationId") long organizationId,@Param("roleId") long roleId);

    @Select("SELECT COUNT(*) FROM tenant_role_binding WHERE tenant_id=#{tenantId} AND role_id=#{roleId} AND status='ACTIVE'")
    int countRoleBindings(@Param("tenantId") long tenantId, @Param("roleId") long roleId);

    @Delete("DELETE FROM role_permission WHERE tenant_id=#{tenantId} AND role_id=#{roleId}")
    void deleteRolePermissions(@Param("tenantId") long tenantId, @Param("roleId") long roleId);

    /** 删除所有租户中已不属于当前资源动作目录的历史授权 */
    @Delete("""
            DELETE permission
            FROM role_permission permission
            LEFT JOIN permission_resource resource
              ON resource.resource_type = permission.resource_type
             AND resource.status = 'ACTIVE'
            LEFT JOIN permission_action action
              ON action.action_code = permission.action_code
             AND action.status = 'ACTIVE'
            LEFT JOIN permission_resource_action resourceAction
              ON resourceAction.resource_type = permission.resource_type
             AND resourceAction.action_code = permission.action_code
            WHERE resource.resource_type IS NULL
               OR action.action_code IS NULL
               OR resourceAction.resource_type IS NULL
            """)
    int deletePermissionsOutsideActiveModel();

    @Insert("INSERT INTO role_permission(tenant_id,role_id,resource_type,action_code) SELECT #{tenantId},#{roleId},r.resource_type,a.action_code FROM permission_resource r JOIN permission_resource_action ra ON ra.resource_type=r.resource_type AND ra.action_code=#{actionCode} JOIN permission_action a ON a.action_code=ra.action_code AND a.status='ACTIVE' WHERE r.resource_type=#{resourceType} AND r.status='ACTIVE'")
    int insertRolePermission(@Param("tenantId") long tenantId, @Param("roleId") long roleId,
                             @Param("resourceType") String resourceType, @Param("actionCode") String actionCode);

    @Insert("INSERT IGNORE INTO role_permission(tenant_id,role_id,resource_type,action_code) SELECT #{tenantId},#{roleId},r.resource_type,a.action_code FROM permission_resource r JOIN permission_resource_action ra ON ra.resource_type=r.resource_type JOIN permission_action a ON a.action_code=ra.action_code WHERE r.status='ACTIVE' AND a.status='ACTIVE'")
    int insertAllRolePermissions(@Param("tenantId") long tenantId,@Param("roleId") long roleId);

    @Select("""
            SELECT permission.resource_type resourceType, permission.action_code actionCode
            FROM role_permission permission
            JOIN permission_resource resource
              ON resource.resource_type = permission.resource_type
             AND resource.status = 'ACTIVE'
            JOIN permission_action action
              ON action.action_code = permission.action_code
             AND action.status = 'ACTIVE'
            JOIN permission_resource_action resourceAction
              ON resourceAction.resource_type = permission.resource_type
             AND resourceAction.action_code = permission.action_code
            WHERE permission.tenant_id=#{tenantId} AND permission.role_id=#{roleId}
            ORDER BY permission.resource_type,permission.action_code
            """)
    List<PermissionPair> findRolePermissions(@Param("tenantId") long tenantId, @Param("roleId") long roleId);

    @Select("SELECT COUNT(*) FROM permission_resource WHERE resource_type=#{resourceType} AND status='ACTIVE' AND abac_protected=1")
    int countAbacEnabledResource(@Param("resourceType") String resourceType);

    @Select("SELECT e.id,e.tenant_field tenantField,e.organization_field organizationField,r.scope_type rowScope,r.user_field userField FROM permission_abac_entity e JOIN permission_resource resource ON resource.resource_type=e.resource_type AND resource.status='ACTIVE' AND resource.abac_protected=1 JOIN abac_row_rule r ON r.entity_id=e.id AND r.tenant_id=#{tenantId} WHERE e.resource_type=#{resourceType} AND e.status='ACTIVE' AND r.package_id=#{packageId} LIMIT 1")
    Optional<ResolvedRow> findResolvedRow(@Param("tenantId") long tenantId, @Param("packageId") long packageId,
                                          @Param("resourceType") String resourceType);

    @Select("SELECT b.package_id FROM abac_package_binding b JOIN abac_package p ON p.id=b.package_id AND p.status='ACTIVE' AND p.deleted_at IS NULL WHERE b.tenant_id=#{tenantId} AND b.subject_type='USER' AND b.subject_id=#{userId} AND b.status='ACTIVE' LIMIT 1")
    Optional<Long> findUserPackage(@Param("tenantId") long tenantId, @Param("userId") long userId);

    @Select("SELECT b.package_id FROM abac_package_binding b JOIN abac_package p ON p.id=b.package_id AND p.status='ACTIVE' AND p.deleted_at IS NULL WHERE b.tenant_id=#{tenantId} AND b.subject_type='ORGANIZATION' AND b.subject_id=#{organizationId} AND b.status='ACTIVE' LIMIT 1")
    Optional<Long> findOrganizationPackage(@Param("tenantId") long tenantId, @Param("organizationId") long organizationId);

    @Select("""
            SELECT f.field_name fieldName,
                   COALESCE(tf.mask_strategy,f.default_mask_strategy) maskStrategy,
                   p.trusted_network_only trustedNetworkOnly,p.time_ranges_json timeRangesJson,
                   p.pc_only pcOnly,p.chromium_browser_only chromiumBrowserOnly
            FROM abac_column_policy p
            JOIN permission_abac_entity e ON e.id=p.entity_id AND e.status='ACTIVE'
            JOIN permission_resource resource ON resource.resource_type=e.resource_type
              AND resource.status='ACTIVE' AND resource.abac_protected=1
            JOIN permission_abac_field f ON f.entity_id=e.id AND f.tenant_visible=1
            LEFT JOIN tenant_sensitive_snapshot ts ON ts.id=(
              SELECT latest.id FROM tenant_sensitive_snapshot latest
              WHERE latest.tenant_id=#{tenantId} ORDER BY latest.snapshot_version DESC LIMIT 1
            )
            LEFT JOIN tenant_sensitive_field tf ON tf.snapshot_id=ts.id AND tf.field_id=f.id
            WHERE p.tenant_id=#{tenantId} AND p.package_id=#{packageId}
              AND e.resource_type=#{resourceType}
              AND COALESCE(tf.mask_strategy,f.default_mask_strategy)<>'NONE'
            """)
    List<ResolvedColumn> findResolvedColumns(@Param("tenantId") long tenantId,
                                             @Param("packageId") long packageId,
                                             @Param("resourceType") String resourceType);

    record ResourceRow(String resourceType, String name, String ownerService, String description, boolean abacProtected, String status) { }
    record ResourceActionRow(String resourceType, String actionCode) { }
    record EntityRow(long id, String resourceType, String ownerService, String schemaName, String tableName,
                     String primaryKeyField, String tenantField, String organizationField, String userFieldsJson,
                     boolean tenantVisible, String status) { }
    record FieldRow(long id, long entityId, String fieldName, String dataType, String columnComment,
                    boolean primaryKey, boolean indexed, boolean sensitive, String defaultMaskStrategy,
                    boolean tenantVisible) { }
    class EntityWrite { public Long id; public String resourceType; public String ownerService; public String schemaName; public String tableName; public String primaryKeyField; public String tenantField; public String organizationField; public String userFieldsJson; public boolean tenantVisible; public String status; }
    record FieldWrite(long entityId, String fieldName, String dataType, String columnComment, boolean primaryKey,
                      boolean indexed, boolean sensitive, String defaultMaskStrategy, boolean tenantVisible) { }
    class BindingWrite { public Long id; public long tenantId; public long userId; public long organizationId; public long roleId; }
    record PermissionPair(String resourceType, String actionCode) { }
    record ResolvedRow(long id, String tenantField, String organizationField, String rowScope, String userField) { }
    record ResolvedColumn(String fieldName,String maskStrategy,boolean trustedNetworkOnly,String timeRangesJson,
                          boolean pcOnly,boolean chromiumBrowserOnly) { }
}
