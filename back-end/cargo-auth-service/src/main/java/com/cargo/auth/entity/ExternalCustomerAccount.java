package com.cargo.auth.entity;

/**
 * 外部购买与竞拍用户实体，对应 external_customer_account
 *
 * 与平台后台 user_account 完全隔离，不具有租户、组织或后台 RBAC 身份
 *
 * - id：外部账号主键。
 * - username：外部用户登录名，必须唯一。
 * - mobile：外部用户手机号，必须唯一。
 * - passwordHash：BCrypt 密码摘要，禁止返回客户端或写入日志。
 * - status：账号状态，ACTIVE 可登录，DISABLED 禁止登录。
 * - tokenVersion：令牌撤销版本，递增后旧访问令牌立即失效。
 */
public class ExternalCustomerAccount {
    private Long id;
    private String username;
    private String mobile;
    private String passwordHash;
    private String status;
    private long tokenVersion;

    public ExternalCustomerAccount() {
    }

    public ExternalCustomerAccount(
            Long id,
            String username,
            String mobile,
            String passwordHash,
            String status,
            long tokenVersion
    ) {
        this.id = id;
        this.username = username;
        this.mobile = mobile;
        this.passwordHash = passwordHash;
        this.status = status;
        this.tokenVersion = tokenVersion;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getMobile() {
        return mobile;
    }

    public void setMobile(String mobile) {
        this.mobile = mobile;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public long getTokenVersion() {
        return tokenVersion;
    }

    public void setTokenVersion(long tokenVersion) {
        this.tokenVersion = tokenVersion;
    }
}
