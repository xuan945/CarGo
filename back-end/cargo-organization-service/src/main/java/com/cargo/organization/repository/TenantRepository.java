package com.cargo.organization.repository;

import com.cargo.organization.entity.Tenant;
import java.util.Optional;
import java.util.List;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** tenant 表访问，仅由平台租户开通流程写入。 */
@Mapper
public interface TenantRepository {
    @Insert("INSERT INTO tenant (tenant_code, name, status) VALUES (#{tenant.tenantCode}, #{tenant.name}, #{tenant.status})")
    @Options(useGeneratedKeys = true, keyProperty = "tenant.id")
    int create(@Param("tenant") Tenant tenant);

    @Select("SELECT id, tenant_code, name, tenant_type, status FROM tenant WHERE tenant_code = #{tenantCode} AND deleted_at IS NULL LIMIT 1")
    @ConstructorArgs({@Arg(column="id", javaType=long.class), @Arg(column="tenant_code", javaType=String.class),
            @Arg(column="name", javaType=String.class), @Arg(column="tenant_type", javaType=String.class), @Arg(column="status", javaType=String.class)})
    Optional<Tenant> findByCode(@Param("tenantCode") String tenantCode);

    @Select("SELECT id, tenant_code, name, tenant_type, status FROM tenant WHERE deleted_at IS NULL ORDER BY id")
    @ConstructorArgs({@Arg(column="id", javaType=long.class), @Arg(column="tenant_code", javaType=String.class),
            @Arg(column="name", javaType=String.class), @Arg(column="tenant_type", javaType=String.class), @Arg(column="status", javaType=String.class)})
    List<Tenant> findAll();

    @Update("UPDATE tenant SET status = #{status} WHERE id = #{tenantId} AND deleted_at IS NULL")
    int updateStatus(@Param("tenantId") long tenantId, @Param("status") String status);
}
