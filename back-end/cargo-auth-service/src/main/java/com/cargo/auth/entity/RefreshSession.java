package com.cargo.auth.entity;

import java.time.Instant;

/**
 * 刷新令牌会话实体，对应数据库表 user_refresh_session。
 *
 * 保存 refresh token 的服务端可撤销状态。JWT 正文和签名不会写入数据库，只保存其 jti，
 * 即使数据库泄露也不能据此伪造令牌。
 *
 * - id：会话主键，对应 user_refresh_session.id，UUID 字符串。
 * - userId：会话所属账号，对应 user_refresh_session.user_id。
 * - tokenId：refresh JWT 的 jti 声明，对应 user_refresh_session.token_id。
 * - expiresAt：会话到期时间，对应 user_refresh_session.expires_at。
 */
public class RefreshSession {
    private String id;
    private long userId;
    private String tokenId;
    private Instant expiresAt;

    public RefreshSession() {
    }

    public RefreshSession(String id, long userId, String tokenId, Instant expiresAt) {
        this.id = id;
        this.userId = userId;
        this.tokenId = tokenId;
        this.expiresAt = expiresAt;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public String getTokenId() { return tokenId; }
    public void setTokenId(String tokenId) { this.tokenId = tokenId; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
}
