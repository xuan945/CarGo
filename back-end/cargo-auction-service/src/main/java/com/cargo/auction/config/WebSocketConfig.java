package com.cargo.auction.config;

import com.cargo.auction.realtime.AuctionWebSocketHandler;
import com.cargo.auction.token.AccessTokenVerifier;
import com.cargo.auction.token.AccessTokenVerifier.CurrentUser;
import java.net.URI;
import java.util.Map;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;

/**
 * 拍卖 WebSocket 接入配置
 *
 * 暴露原生 WebSocket 房间端点，并在握手阶段可选地解析 JWT。
 * 匿名连接仅能订阅公开拍卖，授权判断在订阅消息阶段执行。
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {
    private final AuctionWebSocketHandler handler;
    private final AccessTokenVerifier accessTokenVerifier;
    private final AuctionProperties properties;

    /**
     * 创建 WebSocket 配置
     * 注入消息处理器、令牌校验器和跨域配置
     */
    public WebSocketConfig(
            AuctionWebSocketHandler handler,
            AccessTokenVerifier accessTokenVerifier,
            AuctionProperties properties
    ) {
        this.handler = handler;
        this.accessTokenVerifier = accessTokenVerifier;
        this.properties = properties;
    }

    /**
     * 注册拍卖房间端点
     * accessToken 可由 Authorization 请求头或 access_token 查询参数提供
     */
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/auctions")
                .addInterceptors(new OptionalJwtHandshakeInterceptor(accessTokenVerifier))
                .setAllowedOriginPatterns(properties.webSocketAllowedOriginPatterns());
    }

    /**
     * 在握手阶段保存已验证的可选登录身份
     * 无凭据保持匿名，有凭据但无效时拒绝连接，避免降级绕过令牌失效检查
     */
    private static final class OptionalJwtHandshakeInterceptor implements HandshakeInterceptor {
        private final AccessTokenVerifier accessTokenVerifier;

        /**
         * 创建可选 JWT 握手拦截器
         * 令牌校验逻辑复用 HTTP 接口的统一实现
         */
        private OptionalJwtHandshakeInterceptor(AccessTokenVerifier accessTokenVerifier) {
            this.accessTokenVerifier = accessTokenVerifier;
        }

        /**
         * 提取并校验登录令牌
         * 校验通过的身份存入会话属性供后续订阅授权使用
         */
        @Override
        public boolean beforeHandshake(
                ServerHttpRequest request,
                ServerHttpResponse response,
                WebSocketHandler wsHandler,
                Map<String, Object> attributes
        ) {
            String authorization = request.getHeaders().getFirst("Authorization");
            if (authorization == null || authorization.isBlank()) {
                authorization = queryAccessToken(request.getURI());
            }
            if (authorization == null || authorization.isBlank()) {
                return true;
            }
            String normalized = authorization.startsWith("Bearer ")
                    ? authorization
                    : "Bearer " + authorization;
            CurrentUser currentUser = accessTokenVerifier.verify(normalized);
            attributes.put(AuctionWebSocketHandler.CURRENT_USER_ATTRIBUTE, currentUser);
            return true;
        }

        /**
         * 握手结束后无需清理
         * 会话关闭时由房间处理器清理订阅
         */
        @Override
        public void afterHandshake(
                ServerHttpRequest request,
                ServerHttpResponse response,
                WebSocketHandler wsHandler,
                Exception exception
        ) {
        }

        /**
         * 从查询参数提取浏览器 WebSocket 可传递的 access_token
         * 只读取该字段，避免将无关参数当作身份凭据
         */
        private String queryAccessToken(URI uri) {
            String query = uri.getRawQuery();
            if (query == null || query.isBlank()) {
                return null;
            }
            for (String parameter : query.split("&")) {
                String[] pair = parameter.split("=", 2);
                if (pair.length == 2 && "access_token".equals(pair[0])) {
                    return java.net.URLDecoder.decode(pair[1], java.nio.charset.StandardCharsets.UTF_8);
                }
            }
            return null;
        }
    }
}
