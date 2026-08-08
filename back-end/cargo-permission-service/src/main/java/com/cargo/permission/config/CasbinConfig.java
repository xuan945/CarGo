package com.cargo.permission.config;

import com.cargo.permission.casbin.MySqlCasbinAdapter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.casbin.jcasbin.main.SyncedEnforcer;
import org.casbin.jcasbin.model.Model;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * jCasbin Enforcer 配置
 *
 * 创建线程安全的授权执行器，并加载 CarGo 的 RBAC with domains 模型。
 */
@Configuration
@EnableScheduling
public class CasbinConfig {
    /**
     * 初始化 RBAC with domains 模型和 MySQL Adapter
     */
    @Bean
    public SyncedEnforcer casbinEnforcer(MySqlCasbinAdapter adapter) throws IOException {
        ClassPathResource modelResource = new ClassPathResource("casbin/rbac_with_domains_model.conf");
        String modelText = modelResource.getContentAsString(StandardCharsets.UTF_8);
        Model model = Model.newModelFromString(modelText);
        SyncedEnforcer enforcer = new SyncedEnforcer(model, adapter, false);

        // 策略只能通过业务服务写入，禁止 Enforcer 绕过事务自动持久化
        enforcer.enableAutoSave(false);
        enforcer.enableLog(false);
        return enforcer;
    }
}
