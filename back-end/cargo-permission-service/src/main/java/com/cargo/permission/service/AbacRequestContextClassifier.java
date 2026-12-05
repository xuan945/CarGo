package com.cargo.permission.service;

import inet.ipaddr.IPAddress;
import inet.ipaddr.IPAddressString;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * ABAC 请求环境分类器
 *
 * 信任范围由部署配置的 CIDR 列表决定，设备与浏览器根据受信业务服务转发的 User-Agent 推导。
 */
@Component
public class AbacRequestContextClassifier {
    private final List<IPAddress> trustedNetworks;

    public AbacRequestContextClassifier(@Value("${cargo.permission.trusted-network-cidrs:}") String cidrs) {
        trustedNetworks = Arrays.stream(cidrs.split(","))
                .map(String::trim)
                .filter(cidr -> !cidr.isEmpty())
                .map(AbacRequestContextClassifier::parseNetwork)
                .toList();
    }

    /** 判断受信转发链中的原始客户端是否属于配置的网段。 */
    public boolean isTrustedNetwork(String forwardedFor) {
        if (forwardedFor == null || forwardedFor.isBlank()) {
            return false;
        }
        String clientIp = forwardedFor.split(",", 2)[0].trim();
        IPAddress address = new IPAddressString(clientIp).getAddress();
        if (address == null || address.isMultiple() || address.isPrefixed()) {
            return false;
        }
        return trustedNetworks.stream().anyMatch(network -> network.contains(address));
    }

    private static IPAddress parseNetwork(String cidr) {
        IPAddress network = new IPAddressString(cidr).getAddress();
        if (network == null || !network.isPrefixed() || network.getNetworkPrefixLength() == 0) {
            throw new IllegalArgumentException("CARGO_PERMISSION_TRUSTED_NETWORK_CIDRS 必须包含明确的 CIDR 网段");
        }
        return network.toPrefixBlock();
    }

    /** 将 User-Agent 分类为 PC 或 MOBILE */
    public String deviceType(String userAgent) {
        String normalizedUserAgent = normalize(userAgent);
        boolean mobileDevice = normalizedUserAgent.contains("MOBILE")
                || normalizedUserAgent.contains("ANDROID")
                || normalizedUserAgent.contains("IPHONE")
                || normalizedUserAgent.contains("IPAD");
        return mobileDevice ? "MOBILE" : "PC";
    }

    /** 将 User-Agent 分类为 EDGE、CHROME 或 OTHER */
    public String browser(String userAgent) {
        String normalizedUserAgent = normalize(userAgent);
        if (normalizedUserAgent.contains("EDG/")) {
            return "EDGE";
        }

        boolean chromiumBrowser = normalizedUserAgent.contains("CHROME/");
        boolean excludedChromiumVariant = normalizedUserAgent.contains("OPR/")
                || normalizedUserAgent.contains("SAMSUNGBROWSER");
        if (chromiumBrowser && !excludedChromiumVariant) {
            return "CHROME";
        }
        return "OTHER";
    }

    /** 将可空 User-Agent 标准化为便于稳定匹配的大写文本 */
    private String normalize(String value) {
        return value == null ? "" : value.toUpperCase(java.util.Locale.ROOT);
    }
}
