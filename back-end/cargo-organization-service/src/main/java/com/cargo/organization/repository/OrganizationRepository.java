package com.cargo.organization.repository;

import com.cargo.organization.entity.Organization;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * organization 表访问。
 *
 * 提供组织树查询、组织创建和物化路径更新的 MyBatis 注解 SQL。
 */
@Mapper
public interface OrganizationRepository {

    @Select("""
            SELECT id, tenant_id, organization_id, owner_user_id, parent_id, path, org_type, store_business_type, name, status, version
            FROM organization
            WHERE tenant_id = #{tenantId} AND deleted_at IS NULL
            ORDER BY path, id
            """)
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class),
            @Arg(column = "tenant_id", javaType = long.class),
            @Arg(column = "organization_id", javaType = long.class),
            @Arg(column = "owner_user_id", javaType = long.class),
            @Arg(column = "parent_id", javaType = Long.class),
            @Arg(column = "path", javaType = String.class),
            @Arg(column = "org_type", javaType = String.class),
            @Arg(column = "store_business_type", javaType = String.class),
            @Arg(column = "name", javaType = String.class),
            @Arg(column = "status", javaType = String.class),
            @Arg(column = "version", javaType = long.class)
    })
    List<Organization> findAllByTenantId(@Param("tenantId") long tenantId);

    /** 查询当前组织的有效祖先，按直接上级到根节点排列。 */
    @Select("""
            SELECT ancestor.id
            FROM organization AS ancestor
            JOIN organization AS current_organization
              ON current_organization.id = #{organizationId}
             AND current_organization.tenant_id = #{tenantId}
             AND current_organization.deleted_at IS NULL
            WHERE ancestor.tenant_id = #{tenantId}
              AND ancestor.deleted_at IS NULL
              AND ancestor.status = 'ACTIVE'
              AND ancestor.id <> current_organization.id
              AND current_organization.path LIKE CONCAT(ancestor.path, '%')
            ORDER BY CHAR_LENGTH(ancestor.path) DESC, ancestor.id
            """)
    List<Long> findActiveAncestorIds(
            @Param("tenantId") long tenantId,
            @Param("organizationId") long organizationId
    );

    /** 查询当前组织下未受停用祖先阻断的有效后代组织。 */
    @Select("""
            SELECT descendant.id
            FROM organization AS descendant
            JOIN organization AS current_organization
              ON current_organization.id = #{organizationId}
             AND current_organization.tenant_id = #{tenantId}
             AND current_organization.deleted_at IS NULL
            WHERE descendant.tenant_id = #{tenantId}
              AND descendant.deleted_at IS NULL
              AND descendant.id <> current_organization.id
              AND descendant.path LIKE CONCAT(current_organization.path, '%')
              AND NOT EXISTS (
                  SELECT 1
                  FROM organization AS ancestor
                  WHERE ancestor.tenant_id = #{tenantId}
                    AND ancestor.deleted_at IS NULL
                    AND ancestor.status <> 'ACTIVE'
                    AND descendant.path LIKE CONCAT(ancestor.path, '%')
              )
            ORDER BY descendant.path, descendant.id
            """)
    List<Long> findEffectiveDescendantIds(
            @Param("tenantId") long tenantId,
            @Param("organizationId") long organizationId
    );

    /** 查询租户内未受停用祖先阻断的全部有效组织。 */
    @Select("""
            SELECT candidate.id
            FROM organization AS candidate
            WHERE candidate.tenant_id = #{tenantId}
              AND candidate.deleted_at IS NULL
              AND NOT EXISTS (
                  SELECT 1
                  FROM organization AS ancestor
                  WHERE ancestor.tenant_id = #{tenantId}
                    AND ancestor.deleted_at IS NULL
                    AND ancestor.status <> 'ACTIVE'
                    AND candidate.path LIKE CONCAT(ancestor.path, '%')
              )
            ORDER BY candidate.path, candidate.id
            """)
    List<Long> findEffectiveOrganizationIds(@Param("tenantId") long tenantId);

    @Select("""
            SELECT id, tenant_id, organization_id, owner_user_id, parent_id, path, org_type, store_business_type, name, status, version
            FROM organization
            WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted_at IS NULL
            LIMIT 1
            """)
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class),
            @Arg(column = "tenant_id", javaType = long.class),
            @Arg(column = "organization_id", javaType = long.class),
            @Arg(column = "owner_user_id", javaType = long.class),
            @Arg(column = "parent_id", javaType = Long.class),
            @Arg(column = "path", javaType = String.class),
            @Arg(column = "org_type", javaType = String.class),
            @Arg(column = "store_business_type", javaType = String.class),
            @Arg(column = "name", javaType = String.class),
            @Arg(column = "status", javaType = String.class),
            @Arg(column = "version", javaType = long.class)
    })
    Optional<Organization> findByIdAndTenantId(@Param("id") long id, @Param("tenantId") long tenantId);

    @Select("""
            SELECT COUNT(1)
            FROM organization AS ancestor
            WHERE ancestor.tenant_id = #{tenantId}
              AND ancestor.deleted_at IS NULL
              AND ancestor.status <> 'ACTIVE'
              AND #{path} LIKE CONCAT(ancestor.path, '%')
              AND (#{includeSelf} = TRUE OR ancestor.id <> #{organizationId})
            """)
    long countInactiveAncestors(
            @Param("tenantId") long tenantId,
            @Param("organizationId") long organizationId,
            @Param("path") String path,
            @Param("includeSelf") boolean includeSelf
    );

    @Insert("""
            INSERT INTO organization (tenant_id, organization_id, owner_user_id, parent_id, path, org_type, store_business_type, name, status)
            VALUES (#{organization.tenantId}, #{organization.organizationId}, #{organization.ownerUserId},
                    #{organization.parentId}, #{organization.path}, #{organization.orgType},
                    #{organization.storeBusinessType}, #{organization.name}, #{organization.status})
            """)
    int create(@Param("organization") Organization organization);

    @Select("""
            SELECT id, tenant_id, organization_id, owner_user_id, parent_id, path, org_type, store_business_type, name, status, version
            FROM organization
            WHERE tenant_id = #{tenantId}
              AND parent_id <=> #{parentId}
              AND name = #{name}
              AND deleted_at IS NULL
            LIMIT 1
            """)
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class),
            @Arg(column = "tenant_id", javaType = long.class),
            @Arg(column = "organization_id", javaType = long.class),
            @Arg(column = "owner_user_id", javaType = long.class),
            @Arg(column = "parent_id", javaType = Long.class),
            @Arg(column = "path", javaType = String.class),
            @Arg(column = "org_type", javaType = String.class),
            @Arg(column = "store_business_type", javaType = String.class),
            @Arg(column = "name", javaType = String.class),
            @Arg(column = "status", javaType = String.class),
            @Arg(column = "version", javaType = long.class)
    })
    Optional<Organization> findByTenantParentAndName(
            @Param("tenantId") long tenantId,
            @Param("parentId") Long parentId,
            @Param("name") String name
    );

    @Update("UPDATE organization SET path = #{path} WHERE id = #{id}")
    int updatePath(@Param("id") long id, @Param("path") String path);

    /** 将写入时的占位 organization_id 回填为自增主键。 */
    @Update("UPDATE organization SET organization_id = id WHERE id = #{id} AND organization_id = 0")
    int initializeOrganizationId(@Param("id") long id);

    @Update("""
            UPDATE organization
            SET name = #{organization.name}, org_type = #{organization.orgType},
                store_business_type = #{organization.storeBusinessType}, status = #{organization.status}, version = version + 1
            WHERE id = #{organization.id} AND tenant_id = #{organization.tenantId}
              AND version = #{version} AND deleted_at IS NULL
            """)
    int update(@Param("organization") Organization organization, @Param("version") long version);

    @Select("""
            SELECT COUNT(1) FROM organization
            WHERE tenant_id = #{tenantId} AND parent_id = #{organizationId} AND deleted_at IS NULL
            """)
    long countChildren(@Param("tenantId") long tenantId, @Param("organizationId") long organizationId);

    @Update("""
            UPDATE organization SET deleted_at = CURRENT_TIMESTAMP(3), version = version + 1
            WHERE id = #{organizationId} AND tenant_id = #{tenantId} AND version = #{version}
              AND deleted_at IS NULL
            """)
    int logicalDelete(
            @Param("tenantId") long tenantId,
            @Param("organizationId") long organizationId,
            @Param("version") long version
    );

    @Update("""
            UPDATE organization
            SET parent_id = #{parentId}, path = #{path}, version = version + 1
            WHERE id = #{organizationId} AND tenant_id = #{tenantId} AND version = #{version}
              AND deleted_at IS NULL
            """)
    int move(
            @Param("tenantId") long tenantId,
            @Param("organizationId") long organizationId,
            @Param("parentId") Long parentId,
            @Param("path") String path,
            @Param("version") long version
    );

    @Update("""
            UPDATE organization
            SET path = CONCAT(#{newPathPrefix}, SUBSTRING(path, CHAR_LENGTH(#{oldPathPrefix}) + 1))
            WHERE tenant_id = #{tenantId} AND path LIKE CONCAT(#{oldPathPrefix}, '%')
              AND id <> #{organizationId} AND deleted_at IS NULL
            """)
    int updateDescendantPaths(
            @Param("tenantId") long tenantId,
            @Param("organizationId") long organizationId,
            @Param("oldPathPrefix") String oldPathPrefix,
            @Param("newPathPrefix") String newPathPrefix
    );
}
