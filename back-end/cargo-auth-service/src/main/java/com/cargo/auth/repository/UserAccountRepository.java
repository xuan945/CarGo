package com.cargo.auth.repository;

import com.cargo.auth.entity.UserAccount;
import com.cargo.auth.dto.InternalTenantUserResponse;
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
 * 账号表访问。
 *
 * 当前使用 MyBatis 注解直接声明 SQL：接口方法与一条查询对应，不再为简单 SQL 增加 JDBC
 * 实现类。ConstructorArgs 显式指定数据库列到 record 构造参数的映射，避免依赖隐式命名规则。
 */
@Mapper
public interface UserAccountRepository {

    /** 插入新账号；密码字段必须是 BCrypt 哈希，不能传入明文密码。 */
    @Insert("""
            INSERT INTO user_account (tenant_id, username, full_name, password_hash, status)
            VALUES (#{user.tenantId}, #{user.username}, #{user.fullName}, #{user.passwordHash}, #{user.status})
            """)
    int create(@Param("user") UserAccount user);

    /** 以唯一登录账号查询未逻辑删除的账号。 */
    @Select("""
            SELECT id, tenant_id, username, full_name, password_hash, status, token_version
            FROM user_account
            WHERE username = #{account} AND deleted_at IS NULL
            LIMIT 1
            """)
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class),
            @Arg(column = "tenant_id", javaType = long.class),
            @Arg(column = "username", javaType = String.class),
            @Arg(column = "full_name", javaType = String.class),
            @Arg(column = "password_hash", javaType = String.class),
            @Arg(column = "status", javaType = String.class),
            @Arg(column = "token_version", javaType = long.class)
    })
    Optional<UserAccount> findByAccount(@Param("account") String account);

    /** 令牌刷新时重新读取账号，确保账号停用后令牌不能继续使用。 */
    @Select("""
            SELECT id, tenant_id, username, full_name, password_hash, status, token_version
            FROM user_account
            WHERE id = #{id} AND deleted_at IS NULL
            LIMIT 1
            """)
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class),
            @Arg(column = "tenant_id", javaType = long.class),
            @Arg(column = "username", javaType = String.class),
            @Arg(column = "full_name", javaType = String.class),
            @Arg(column = "password_hash", javaType = String.class),
            @Arg(column = "status", javaType = String.class),
            @Arg(column = "token_version", javaType = long.class)
    })
    Optional<UserAccount> findById(@Param("id") long id);

    /** 仅供受信服务选择首个租户管理员，返回启用账号的安全摘要。 */
    @Select("""
            SELECT id,username,full_name AS fullName,status
            FROM user_account
            WHERE deleted_at IS NULL AND status='ACTIVE'
              AND (CAST(id AS CHAR)=#{keyword} OR username LIKE CONCAT('%',#{keyword},'%')
                   OR full_name LIKE CONCAT('%',#{keyword},'%'))
            ORDER BY id
            LIMIT #{limit}
            """)
    List<InternalTenantUserResponse> searchActiveUsers(
            @Param("keyword") String keyword,
            @Param("limit") int limit
    );

    /** 受信业务服务按权威业务成员 ID 批量读取启用账号摘要。 */
    @Select("""
            <script>
            SELECT id,username,full_name AS fullName,status
            FROM user_account
            WHERE deleted_at IS NULL AND status='ACTIVE'
              AND id IN
              <foreach item='id' collection='userIds' open='(' separator=',' close=')'>#{id}</foreach>
            ORDER BY id
            </script>
            """)
    List<InternalTenantUserResponse> findActiveUsersByIds(@Param("userIds") List<Long> userIds);

    /**
     * 递增账号令牌版本，使所有旧 access token 失效
     */
    @Update("""
            UPDATE user_account SET token_version = token_version + 1
            WHERE id = #{userId} AND deleted_at IS NULL
            """)
    int increaseTokenVersion(@Param("userId") long userId);
}
