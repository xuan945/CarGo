package com.cargo.auth.repository;

import java.util.List;
import java.util.Optional;
import com.cargo.auth.dto.TenantOption;
import com.cargo.auth.dto.InternalTenantUserResponse;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 平台账号与租户成员关系的数据访问边界 */
@Mapper
public interface UserTenantMembershipRepository {
    @Select("SELECT tenant_id FROM user_tenant_membership WHERE user_id=#{userId} AND status='ACTIVE' ORDER BY is_default DESC,id LIMIT 1")
    Optional<Long> findDefaultTenantId(@Param("userId") long userId);

    @Select("SELECT tenant_id FROM user_tenant_membership WHERE user_id=#{userId} AND status='ACTIVE' ORDER BY is_default DESC,id")
    List<Long> findActiveTenantIds(@Param("userId") long userId);

    @Select("SELECT m.tenant_id AS tenantId,t.name AS tenantName,t.tenant_type AS tenantType FROM user_tenant_membership m JOIN tenant t ON t.id=m.tenant_id AND t.status='ACTIVE' AND t.deleted_at IS NULL WHERE m.user_id=#{userId} AND m.status='ACTIVE' ORDER BY m.is_default DESC,m.id")
    List<TenantOption> findActiveTenants(@Param("userId") long userId);

    @Select("SELECT COUNT(*) FROM user_tenant_membership WHERE user_id=#{userId} AND tenant_id=#{tenantId} AND status='ACTIVE'")
    int countActive(@Param("userId") long userId, @Param("tenantId") long tenantId);

    /** 统计账号当前有效的租户成员关系，用于识别尚未分配租户的账号。 */
    @Select("SELECT COUNT(*) FROM user_tenant_membership WHERE user_id=#{userId} AND status='ACTIVE'")
    int countActiveMemberships(@Param("userId") long userId);

    @Insert("INSERT INTO user_tenant_membership(user_id,tenant_id,status,is_default) " +
            "VALUES(#{userId},#{tenantId},'ACTIVE',#{defaultTenant}) " +
            "ON DUPLICATE KEY UPDATE status='ACTIVE'")
    void add(@Param("userId") long userId, @Param("tenantId") long tenantId, @Param("defaultTenant") boolean defaultTenant);

    @Update("UPDATE user_tenant_membership SET is_default=(tenant_id=#{tenantId}) WHERE user_id=#{userId} AND status='ACTIVE'")
    void setDefault(@Param("userId") long userId, @Param("tenantId") long tenantId);

    /** 仅返回指定租户的活跃账号，关键词为空时可用于管理页全量加载。 */
    @Select("""
            SELECT u.id,u.username,u.full_name AS fullName,u.status
            FROM user_tenant_membership m
            JOIN user_account u ON u.id=m.user_id AND u.deleted_at IS NULL
            WHERE m.tenant_id=#{tenantId} AND m.status='ACTIVE'
              AND (#{keyword} IS NULL OR #{keyword}=''
                   OR u.username LIKE CONCAT('%',#{keyword},'%')
                   OR u.full_name LIKE CONCAT('%',#{keyword},'%'))
            ORDER BY u.id
            LIMIT #{limit}
            """)
    List<InternalTenantUserResponse> findTenantUsers(
            @Param("tenantId") long tenantId,
            @Param("keyword") String keyword,
            @Param("limit") int limit
    );
}
