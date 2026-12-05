package com.cargo.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 认证服务密码安全组件配置
 *
 * 统一提供 BCrypt 编码器，避免业务 Service 自行选择不一致的密码算法。
 */
@Configuration
public class PasswordConfig {
    /**
     * 账号密码仅保存 BCrypt 哈希值。认证时使用 matches 比对，禁止自行进行明文或
     * 可逆加密比较。
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
