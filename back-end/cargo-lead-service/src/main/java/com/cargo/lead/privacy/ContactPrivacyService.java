package com.cargo.lead.privacy;

import com.cargo.lead.config.LeadProperties;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/** 使用 AES-GCM 加密联系方式并用 HMAC-SHA256生成稳定手机号检索值 */
@Component
public class ContactPrivacyService {
    private final byte[] encryptionKey;
    private final byte[] hashKey;
    private final SecureRandom secureRandom = new SecureRandom();

    /** 从配置加载隐私密钥，部署环境可覆盖开发默认值 */
    public ContactPrivacyService(LeadProperties properties) {
        this.encryptionKey = decodeKey(properties.privacyKey(), "CARGO_LEAD_PRIVACY_KEY");
        this.hashKey = decodeKey(properties.mobileHashKey(), "CARGO_LEAD_MOBILE_HASH_KEY");
    }

    /** 加密姓名或手机号并将随机 IV 与密文一起保存 */
    public byte[] encrypt(String value) {
        try {
            byte[] iv = new byte[12];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(encryptionKey, "AES"), new GCMParameterSpec(128, iv));
            byte[] ciphertext = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(ciphertext, 0, payload, iv.length, ciphertext.length);
            return payload;
        } catch (Exception exception) {
            throw new IllegalStateException("联系方式加密失败", exception);
        }
    }

    /** 解密授权用户可见的联系方式 */
    public String decrypt(byte[] payload) {
        try {
            byte[] iv = java.util.Arrays.copyOfRange(payload, 0, 12);
            byte[] ciphertext = java.util.Arrays.copyOfRange(payload, 12, payload.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(encryptionKey, "AES"), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new IllegalStateException("联系方式解密失败", exception);
        }
    }

    /** 生成不可逆手机号检索哈希 */
    public String mobileHash(String mobile) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hashKey, "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal(mobile.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("手机号哈希失败", exception);
        }
    }

    /** 解析 Base64 密钥并校验 AES-256 所需长度 */
    private byte[] decodeKey(String value, String variableName) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(variableName + "未配置");
        }
        byte[] key = Base64.getDecoder().decode(value);
        if (key.length != 32) {
            throw new IllegalStateException(variableName + "必须是32字节Base64密钥");
        }
        return key;
    }
}
