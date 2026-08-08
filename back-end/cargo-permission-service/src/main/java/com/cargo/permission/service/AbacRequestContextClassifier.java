package com.cargo.permission.service;

import org.springframework.stereotype.Component;

/**
 * ABAC 请求环境分类器
 *
 * 可信内网只接受 ZeroTier 172.26.0.0/16；设备与浏览器从受信业务服务转发的原始 User-Agent 推导
 */
@Component
public class AbacRequestContextClassifier {
    public boolean isZeroTier(String forwardedFor){if(forwardedFor==null)return false;String ip=forwardedFor.split(",",2)[0].trim();return ip.startsWith("172.26.");}
    public String deviceType(String userAgent){String value=normalize(userAgent);return value.contains("MOBILE")||value.contains("ANDROID")||value.contains("IPHONE")||value.contains("IPAD")?"MOBILE":"PC";}
    public String browser(String userAgent){String value=normalize(userAgent);if(value.contains("EDG/"))return "EDGE";if(value.contains("CHROME/")&&!value.contains("OPR/")&&!value.contains("SAMSUNGBROWSER"))return "CHROME";return "OTHER";}
    private String normalize(String value){return value==null?"":value.toUpperCase(java.util.Locale.ROOT);}
}
