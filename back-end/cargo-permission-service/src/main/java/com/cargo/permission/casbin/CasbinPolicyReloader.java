package com.cargo.permission.casbin;

import java.util.concurrent.TimeUnit;
import org.casbin.jcasbin.main.SyncedEnforcer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * jCasbin 策略重载组件
 *
 * 在策略或成员关系事务提交后刷新内存策略，
 * 并通过定时重载保证多实例的策略最终一致。
 */
@Component
public class CasbinPolicyReloader {
    private static final Logger LOGGER = LoggerFactory.getLogger(CasbinPolicyReloader.class);
    private final SyncedEnforcer enforcer;

    /**
     * 创建策略重载组件
     */
    public CasbinPolicyReloader(SyncedEnforcer enforcer) {
        this.enforcer = enforcer;
    }

    /**
     * 将策略重载延迟到当前业务事务成功提交之后
     */
    public void reloadAfterCommit() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            reloadNow();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                reloadNow();
            }
        });
    }

    /**
     * 定期从 MySQL 刷新策略，使多实例最终收敛到同一策略版本
     */
    @Scheduled(
            fixedDelayString = "${cargo.permission.casbin-auto-reload-seconds:30}",
            timeUnit = TimeUnit.SECONDS
    )
    public void scheduledReload() {
        reloadNow();
    }

    /**
     * 重新加载内存策略，失败时记录异常并等待定时重试
     */
    private void reloadNow() {
        try {
            enforcer.loadPolicy();
        } catch (RuntimeException exception) {
            LOGGER.error("jCasbin policy reload failed", exception);
        }
    }
}
