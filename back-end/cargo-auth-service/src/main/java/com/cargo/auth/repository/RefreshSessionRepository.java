package com.cargo.auth.repository;

import com.cargo.auth.entity.RefreshSession;
import java.time.Instant;
import java.util.Optional;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * refresh token 会话表访问，支持撤销和一次性轮换。
 *
 * 每个方法以 MyBatis 注解声明一条 SQL。#{...} 是预编译参数绑定，不会把参数直接
 * 拼接进 SQL，因此可避免 SQL 注入。
 */
@Mapper
public interface RefreshSessionRepository {

    /** 保存新签发 refresh token 的唯一标识和过期时间，令牌正文不入库。 */
    @Insert("""
            INSERT INTO user_refresh_session (id, user_id, token_id, expires_at)
            VALUES (#{session.id}, #{session.userId}, #{session.tokenId}, #{session.expiresAt})
            """)
    int create(@Param("session") RefreshSession session);

    /** 只返回未撤销、未过期的会话，防止已使用令牌被重放。 */
    @Select("""
            SELECT id, user_id, token_id, expires_at
            FROM user_refresh_session
            WHERE token_id = #{tokenId} AND revoked_at IS NULL AND expires_at > #{now}
            LIMIT 1
            """)
    @ConstructorArgs({
            @Arg(column = "id", javaType = String.class),
            @Arg(column = "user_id", javaType = long.class),
            @Arg(column = "token_id", javaType = String.class),
            @Arg(column = "expires_at", javaType = Instant.class)
    })
    Optional<RefreshSession> findActiveByTokenId(@Param("tokenId") String tokenId, @Param("now") Instant now);

    /** 重复撤销保持幂等，不泄露该会话是否已被使用。 */
    @Update("UPDATE user_refresh_session SET revoked_at = CURRENT_TIMESTAMP(3) WHERE id = #{sessionId}")
    int revoke(@Param("sessionId") String sessionId);

    /**
     * 撤销用户全部有效 refresh session
     */
    @Update("""
            UPDATE user_refresh_session SET revoked_at = CURRENT_TIMESTAMP(3)
            WHERE user_id = #{userId} AND revoked_at IS NULL
            """)
    int revokeAllByUserId(@Param("userId") long userId);
}
