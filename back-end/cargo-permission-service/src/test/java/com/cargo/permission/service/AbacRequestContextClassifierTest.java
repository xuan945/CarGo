package com.cargo.permission.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 验证可信网段匹配，以及浏览器和设备的分类。 */
class AbacRequestContextClassifierTest {
    private final AbacRequestContextClassifier classifier =
            new AbacRequestContextClassifier("192.0.2.0/24, 2001:db8::/32");

    @Test
    void classifiesTrustedEdgeOnPc() {
        String userAgent = "Mozilla/5.0 (Windows NT 10.0) Chrome/126.0 Edg/126.0";
        assertTrue(classifier.isTrustedNetwork("192.0.2.8, 203.0.113.7"));
        assertTrue(classifier.isTrustedNetwork("2001:db8::42"));
        assertEquals("PC", classifier.deviceType(userAgent));
        assertEquals("EDGE", classifier.browser(userAgent));
    }

    @Test
    void rejectsUntrustedOrInvalidAddresses() {
        assertFalse(classifier.isTrustedNetwork("203.0.113.8, 192.0.2.8"));
        assertFalse(classifier.isTrustedNetwork("192.0.2.invalid"));
        assertFalse(new AbacRequestContextClassifier("").isTrustedNetwork("192.0.2.8"));
        assertEquals("MOBILE", classifier.deviceType("Mozilla/5.0 iPhone Safari/605.1"));
        assertEquals("OTHER", classifier.browser("Mozilla/5.0 Firefox/128.0"));
    }
}
