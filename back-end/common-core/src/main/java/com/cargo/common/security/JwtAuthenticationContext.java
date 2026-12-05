package com.cargo.common.security;

import com.cargo.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 从当前 HTTP request 中获取 Filter 已经认证好的用户
 *
 * 身份由 JwtAuthenticationFilter 在进入 Controller 前写入，请求结束后随请求对象一并释放，不使用 ThreadLocal 保存业务身份，避免线程池复用造成身份串扰。
 */
public final class JwtAuthenticationContext {
    // 仅包内 Filter 可写入，业务代码只能通过受控读取方法取得身份
    static final String PRINCIPAL_ATTRIBUTE = JwtAuthenticationContext.class.getName() + ".principal";

    private JwtAuthenticationContext() { }

    /**
     * 返回指定类型的当前身份，不存在或类型不匹配时返回 null
     */
    public static <T> T principalOrNull(Class<T> principalType) {
        // 不对身份对象做字符串化或日志输出，避免服务私有身份中包含敏感声明
        Object principal = principal();
        return principalType.isInstance(principal) ? principalType.cast(principal) : null;
    }

    /**
     * 返回指定类型的当前身份，未认证时抛出统一 401 错误
     */
    public static <T> T requirePrincipal(Class<T> principalType) {
        T principal = principalOrNull(principalType);
        if (principal == null) {
            throw new BusinessException(
                    "UNAUTHENTICATED",
                    "未登录或令牌无效",
                    HttpStatus.UNAUTHORIZED
            );
        }
        return principal;
    }

    /**
     * 从当前 Servlet request 读取 Filter 已认证身份
     */
    private static Object principal() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        HttpServletRequest request = attributes.getRequest();
        return request.getAttribute(PRINCIPAL_ATTRIBUTE);
    }
}
