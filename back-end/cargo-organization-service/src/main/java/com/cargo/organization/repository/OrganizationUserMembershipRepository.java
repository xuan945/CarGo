package com.cargo.organization.repository;

import com.cargo.organization.entity.OrganizationUserMembership;
import java.util.Optional;
import java.util.List;
import com.cargo.organization.dto.OrganizationContextResponse;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * organization_user_membership 表访问。
 *
 * 创建并查询用户加入组织的成员关系。
 */
@Mapper
public interface OrganizationUserMembershipRepository {

    @Select("""
            SELECT o.id, o.name, o.org_type AS orgType
            FROM organization_user_membership m JOIN organization o ON o.id=m.organization_id
            WHERE m.tenant_id=#{tenantId} AND m.user_id=#{userId} AND m.status='ACTIVE'
              AND m.deleted_at IS NULL AND o.status='ACTIVE' AND o.deleted_at IS NULL
            ORDER BY o.path, o.id
            """)
    List<OrganizationContextResponse> findActiveContextsByUser(@Param("tenantId") long tenantId, @Param("userId") long userId);

    @Insert("""
            INSERT INTO organization_user_membership (tenant_id, organization_id, owner_user_id, user_id, status)
            VALUES (#{tenantId}, #{organizationId}, #{ownerUserId}, #{userId}, 'ACTIVE')
            """)
    int create(
            @Param("tenantId") long tenantId,
            @Param("organizationId") long organizationId,
            @Param("userId") long userId,
            @Param("ownerUserId") long ownerUserId
    );

    @Select("""
            SELECT id, tenant_id, organization_id, owner_user_id, user_id, status, version
            FROM organization_user_membership
            WHERE organization_id = #{organizationId} AND user_id = #{userId} AND deleted_at IS NULL
            LIMIT 1
            """)
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class),
            @Arg(column = "tenant_id", javaType = long.class),
            @Arg(column = "organization_id", javaType = long.class),
            @Arg(column = "owner_user_id", javaType = long.class),
            @Arg(column = "user_id", javaType = long.class),
            @Arg(column = "status", javaType = String.class),
            @Arg(column = "version", javaType = long.class)
    })
    Optional<OrganizationUserMembership> findByOrganizationAndUser(
            @Param("organizationId") long organizationId,
            @Param("userId") long userId
    );

    /** 查询用户在指定租户中唯一的未删除组织成员关系。 */
    @Select("""
            SELECT id, tenant_id, organization_id, owner_user_id, user_id, status, version
            FROM organization_user_membership
            WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND deleted_at IS NULL
            LIMIT 1
            """)
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class),
            @Arg(column = "tenant_id", javaType = long.class),
            @Arg(column = "organization_id", javaType = long.class),
            @Arg(column = "owner_user_id", javaType = long.class),
            @Arg(column = "user_id", javaType = long.class),
            @Arg(column = "status", javaType = String.class),
            @Arg(column = "version", javaType = long.class)
    })
    Optional<OrganizationUserMembership> findByTenantAndUser(
            @Param("tenantId") long tenantId,
            @Param("userId") long userId
    );

    @Select("""
            SELECT id, tenant_id, organization_id, owner_user_id, user_id, status, version
            FROM organization_user_membership
            WHERE id = #{id} AND deleted_at IS NULL
            LIMIT 1
            """)
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class),
            @Arg(column = "tenant_id", javaType = long.class),
            @Arg(column = "organization_id", javaType = long.class),
            @Arg(column = "owner_user_id", javaType = long.class),
            @Arg(column = "user_id", javaType = long.class),
            @Arg(column = "status", javaType = String.class),
            @Arg(column = "version", javaType = long.class)
    })
    Optional<OrganizationUserMembership> findById(@Param("id") long id);

    @Select("""
            SELECT COUNT(1) FROM organization_user_membership
            WHERE organization_id = #{organizationId} AND status = 'ACTIVE' AND deleted_at IS NULL
            """)
    long countActiveByOrganizationId(@Param("organizationId") long organizationId);

    /** 删除组织前检查所有未删除的成员关系，停用成员也不能被遗留在已删除组织上。 */
    @Select("""
            SELECT COUNT(1) FROM organization_user_membership
            WHERE organization_id = #{organizationId} AND deleted_at IS NULL
            """)
    long countExistingByOrganizationId(@Param("organizationId") long organizationId);

    @Select("""
            SELECT id, tenant_id, organization_id, owner_user_id, user_id, status, version
            FROM organization_user_membership
            WHERE organization_id = #{organizationId}
              AND status = 'ACTIVE'
              AND deleted_at IS NULL
            ORDER BY id
            """)
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class),
            @Arg(column = "tenant_id", javaType = long.class),
            @Arg(column = "organization_id", javaType = long.class),
            @Arg(column = "owner_user_id", javaType = long.class),
            @Arg(column = "user_id", javaType = long.class),
            @Arg(column = "status", javaType = String.class),
            @Arg(column = "version", javaType = long.class)
    })
    List<OrganizationUserMembership> findActiveByOrganizationId(@Param("organizationId") long organizationId);

    @Update("""
            UPDATE organization_user_membership
            SET status = #{status},
                inactivated_at = CASE WHEN #{status} = 'INACTIVE' THEN CURRENT_TIMESTAMP(3) ELSE NULL END,
                version = version + 1
            WHERE id = #{membershipId} AND version = #{version} AND deleted_at IS NULL
            """)
    int updateStatus(
            @Param("membershipId") long membershipId,
            @Param("status") String status,
            @Param("version") long version
    );

    @Update("""
            UPDATE organization_user_membership
            SET deleted_at = CURRENT_TIMESTAMP(3), version = version + 1
            WHERE id = #{membershipId} AND deleted_at IS NULL
            """)
    int logicalDelete(@Param("membershipId") long membershipId);

    /** 恢复用户在当前租户的唯一成员行，并挂载到新的组织节点。 */
    @Update("""
            UPDATE organization_user_membership
            SET organization_id = #{organizationId}, owner_user_id = #{ownerUserId},
                status = 'ACTIVE', deleted_at = NULL, inactivated_at = NULL, version = version + 1
            WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND deleted_at IS NOT NULL
            """)
    int restoreByTenantAndUser(
            @Param("tenantId") long tenantId,
            @Param("organizationId") long organizationId,
            @Param("userId") long userId,
            @Param("ownerUserId") long ownerUserId
    );

    @Select("""
            SELECT id, tenant_id, organization_id, owner_user_id, user_id, status, version
            FROM organization_user_membership
            WHERE organization_id = #{organizationId} AND deleted_at IS NULL
              AND (#{status} IS NULL OR status = #{status})
            ORDER BY id
            LIMIT #{limit} OFFSET #{offset}
            """)
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class),
            @Arg(column = "tenant_id", javaType = long.class),
            @Arg(column = "organization_id", javaType = long.class),
            @Arg(column = "owner_user_id", javaType = long.class),
            @Arg(column = "user_id", javaType = long.class),
            @Arg(column = "status", javaType = String.class),
            @Arg(column = "version", javaType = long.class)
    })
    List<OrganizationUserMembership> findPageByOrganizationId(
            @Param("organizationId") long organizationId,
            @Param("status") String status,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Select("""
            SELECT COUNT(1) FROM organization_user_membership
            WHERE organization_id = #{organizationId} AND deleted_at IS NULL
              AND (#{status} IS NULL OR status = #{status})
            """)
    long countByOrganizationIdAndStatus(
            @Param("organizationId") long organizationId,
            @Param("status") String status
    );
}
