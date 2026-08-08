package com.cargo.permission.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 验证 ZeroTier、浏览器和设备条件不能由前端自由声明 */
class AbacRequestContextClassifierTest {
    private final AbacRequestContextClassifier classifier=new AbacRequestContextClassifier();
    @Test void classifiesTrustedEdgeOnPc(){String userAgent="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0 Safari/537.36 Edg/126.0";assertTrue(classifier.isZeroTier("172.26.99.10, 10.0.0.1"));assertEquals("PC",classifier.deviceType(userAgent));assertEquals("EDGE",classifier.browser(userAgent));}
    @Test void rejectsPublicMobileAndUnsupportedBrowser(){assertFalse(classifier.isZeroTier("203.0.113.8"));assertEquals("MOBILE",classifier.deviceType("Mozilla/5.0 iPhone Safari/605.1"));assertEquals("OTHER",classifier.browser("Mozilla/5.0 Firefox/128.0"));}
}
