package com.cargo.auth.entity;

/**
 * 用户账号实体，对应数据库表 user_account。
 *
 * 承载认证流程所需的最小账号字段，不承载组织成员、角色或权限等由后续服务管理的领域数据。
 *
 * - id：账号主键，对应 user_account.id。
 * - tenantId：账号所属租户 ID，对应 user_account.tenant_id，写入 JWT。
 * - username：唯一登录名，对应 user_account.username。
 * - fullName：可重复的用户姓名，对应 user_account.full_name，仅用于人员识别，不能用于登录。
 * - passwordHash：BCrypt 密码哈希，对应 user_account.password_hash，绝不返回给客户端。
 * - status：账号状态，对应 user_account.status。当前取值为 ACTIVE（可登录）；非 ACTIVE 的值一律拒绝登录和刷新。
 * - tokenVersion：令牌撤销版本，对应 user_account.token_version；递增后旧 access token 立即失效。
 */
public class UserAccount {
    private long id;
    private long tenantId;
    private String username;
    private String fullName;
    private String passwordHash;
    private String status;
    private long tokenVersion;

    public UserAccount() {
    }

    public UserAccount(
            long id,
            long tenantId,
            String username,
            String fullName,
            String passwordHash,
            String status,
            long tokenVersion
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.username = username;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.status = status;
        this.tokenVersion = tokenVersion;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getTenantId() { return tenantId; }
    public void setTenantId(long tenantId) { this.tenantId = tenantId; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public long getTokenVersion() { return tokenVersion; }
    public void setTokenVersion(long tokenVersion) { this.tokenVersion = tokenVersion; }
}
