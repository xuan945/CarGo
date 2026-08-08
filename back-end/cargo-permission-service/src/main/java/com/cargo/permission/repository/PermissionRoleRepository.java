package com.cargo.permission.repository;

import com.cargo.permission.entity.PermissionRole;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 权限中心 role 表访问。
 *
 * 角色仅由权限中心创建、修改、逻辑删除和查询。
 */
@Mapper
public interface PermissionRoleRepository {
    @Select("SELECT id,tenant_id,code,name,description,scope_level AS scope_type,is_builtin,status,version FROM role WHERE scope_level='PLATFORM' AND deleted_at IS NULL ORDER BY id")
    @ConstructorArgs({@Arg(column="id", javaType=long.class), @Arg(column="tenant_id", javaType=Long.class),
            @Arg(column="code", javaType=String.class), @Arg(column="name", javaType=String.class), @Arg(column="description", javaType=String.class),
            @Arg(column="scope_type", javaType=String.class), @Arg(column="is_builtin", javaType=boolean.class), @Arg(column="status", javaType=String.class), @Arg(column="version", javaType=long.class)})
    List<PermissionRole> findPlatformRoles();

    @Select("SELECT id,tenant_id,code,name,description,scope_level AS scope_type,is_builtin,status,version FROM role WHERE tenant_id IS NULL AND code=#{code} AND scope_level='PLATFORM' AND status='ACTIVE' AND deleted_at IS NULL LIMIT 1")
    @ConstructorArgs({@Arg(column="id", javaType=long.class), @Arg(column="tenant_id", javaType=Long.class),
            @Arg(column="code", javaType=String.class), @Arg(column="name", javaType=String.class), @Arg(column="description", javaType=String.class),
            @Arg(column="scope_type", javaType=String.class), @Arg(column="is_builtin", javaType=boolean.class), @Arg(column="status", javaType=String.class), @Arg(column="version", javaType=long.class)})
    Optional<PermissionRole> findActivePlatformRoleByCode(@Param("code") String code);

    @Select("SELECT COUNT(*) FROM role WHERE tenant_id IS NULL AND code=#{code} AND deleted_at IS NULL")
    int countPlatformRoleByCode(@Param("code") String code);

    @Insert("INSERT INTO role(tenant_id,code,name,description,scope_type,scope_level,is_builtin,status) VALUES(NULL,#{role.code},#{role.name},#{role.description},'TENANT','PLATFORM',1,'ACTIVE')")
    @Options(useGeneratedKeys=true,keyProperty="role.id")
    int createPlatformRole(@Param("role") PermissionRole role);

    @Select("SELECT id,tenant_id,code,name,description,scope_level AS scope_type,is_builtin,status,version FROM role WHERE id=#{roleId} AND scope_level='PLATFORM' AND deleted_at IS NULL LIMIT 1")
    @ConstructorArgs({@Arg(column="id", javaType=long.class), @Arg(column="tenant_id", javaType=Long.class),
            @Arg(column="code", javaType=String.class), @Arg(column="name", javaType=String.class), @Arg(column="description", javaType=String.class),
            @Arg(column="scope_type", javaType=String.class), @Arg(column="is_builtin", javaType=boolean.class), @Arg(column="status", javaType=String.class), @Arg(column="version", javaType=long.class)})
    Optional<PermissionRole> findPlatformRoleById(@Param("roleId") long roleId);

    @Update("UPDATE role SET name=#{role.name}, description=#{role.description}, status=#{role.status}, version=version+1 WHERE id=#{role.id} AND scope_level='PLATFORM' AND version=#{version} AND deleted_at IS NULL")
    int updatePlatformRole(@Param("role") PermissionRole role, @Param("version") long version);

    @Select("""
            SELECT id, tenant_id, code, name, description, scope_level AS scope_type, is_builtin, status, version
            FROM role
            WHERE (tenant_id = #{tenantId} OR tenant_id IS NULL) AND deleted_at IS NULL
              AND NOT (scope_level = 'PLATFORM' AND code = 'PLATFORM_SUPER_ADMIN')
            ORDER BY is_builtin DESC, id
            """)
    @ConstructorArgs({@Arg(column="id", javaType=long.class), @Arg(column="tenant_id", javaType=Long.class),
            @Arg(column="code", javaType=String.class), @Arg(column="name", javaType=String.class), @Arg(column="description", javaType=String.class),
            @Arg(column="scope_type", javaType=String.class), @Arg(column="is_builtin", javaType=boolean.class), @Arg(column="status", javaType=String.class), @Arg(column="version", javaType=long.class)})
    List<PermissionRole> findAvailableByTenantId(@Param("tenantId") long tenantId);

    @Select("""
            SELECT id, tenant_id, code, name, description, scope_level AS scope_type, is_builtin, status, version
            FROM role
            WHERE id = #{roleId} AND (tenant_id = #{tenantId} OR tenant_id IS NULL) AND deleted_at IS NULL
            LIMIT 1
            """)
    @ConstructorArgs({@Arg(column="id", javaType=long.class), @Arg(column="tenant_id", javaType=Long.class),
            @Arg(column="code", javaType=String.class), @Arg(column="name", javaType=String.class), @Arg(column="description", javaType=String.class),
            @Arg(column="scope_type", javaType=String.class), @Arg(column="is_builtin", javaType=boolean.class), @Arg(column="status", javaType=String.class), @Arg(column="version", javaType=long.class)})
    Optional<PermissionRole> findByIdForTenant(@Param("roleId") long roleId, @Param("tenantId") long tenantId);

    @Insert("""
            INSERT INTO role (tenant_id, code, name, description, scope_type, scope_level, is_builtin, status)
            VALUES (#{role.tenantId}, #{role.code}, #{role.name}, #{role.description}, 'TENANT', 'TENANT', 0, 'ACTIVE')
            """)
    @Options(useGeneratedKeys = true, keyProperty = "role.id")
    int create(@Param("role") PermissionRole role);

    /** 创建不可由租户自行修改或删除的租户超级管理员角色。 */
    @Insert("""
            INSERT INTO role (tenant_id, code, name, description, scope_type, scope_level, is_builtin, status)
            VALUES (#{role.tenantId}, #{role.code}, #{role.name}, #{role.description}, 'TENANT', 'TENANT', 1, 'ACTIVE')
            """)
    @Options(useGeneratedKeys = true, keyProperty = "role.id")
    int createBuiltin(@Param("role") PermissionRole role);

    /** 按租户和编码读取角色，用于幂等的租户开通。 */
    @Select("""
            SELECT id, tenant_id, code, name, description, scope_level AS scope_type, is_builtin, status, version
            FROM role WHERE tenant_id = #{tenantId} AND code = #{code} AND deleted_at IS NULL LIMIT 1
            """)
    @ConstructorArgs({@Arg(column="id", javaType=long.class), @Arg(column="tenant_id", javaType=Long.class),
            @Arg(column="code", javaType=String.class), @Arg(column="name", javaType=String.class), @Arg(column="description", javaType=String.class),
            @Arg(column="scope_type", javaType=String.class), @Arg(column="is_builtin", javaType=boolean.class), @Arg(column="status", javaType=String.class), @Arg(column="version", javaType=long.class)})
    Optional<PermissionRole> findByTenantIdAndCode(@Param("tenantId") long tenantId, @Param("code") String code);

    @Update("""
            UPDATE role SET name=#{role.name}, description=#{role.description},
            status=#{role.status}, version=version+1 WHERE id=#{role.id} AND tenant_id=#{role.tenantId}
            AND version=#{version} AND deleted_at IS NULL
            """)
    int update(@Param("role") PermissionRole role, @Param("version") long version);

    @Update("""
            UPDATE role SET deleted_at=CURRENT_TIMESTAMP(3), version=version+1 WHERE id=#{roleId}
            AND tenant_id=#{tenantId} AND is_builtin=0 AND version=#{version} AND deleted_at IS NULL
            """)
    int logicalDelete(@Param("roleId") long roleId, @Param("tenantId") long tenantId, @Param("version") long version);

    @Update("""
            UPDATE role SET version = version + 1
            WHERE id = #{roleId} AND tenant_id = #{tenantId} AND version = #{version} AND deleted_at IS NULL
            """)
    int increaseVersion(@Param("roleId") long roleId, @Param("tenantId") long tenantId, @Param("version") long version);
}
