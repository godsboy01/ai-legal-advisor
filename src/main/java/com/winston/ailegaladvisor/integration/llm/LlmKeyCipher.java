package com.winston.ailegaladvisor.integration.llm;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * LLM API Key 加解密（AES-GCM）。
 * <p>
 * 【学习】密钥来自 app.llm.crypto-key，经 SHA-256 得到 32 字节；密文格式 base64(iv + ciphertext)。
 */
@Component
public class LlmKeyCipher {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;

    private final LlmProperties llmProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public LlmKeyCipher(LlmProperties llmProperties) {
        this.llmProperties = llmProperties;
    }

    public String encrypt(String plain) {
        if (!StringUtils.hasText(plain)) {
            throw new IllegalArgumentException("apiKey 不能为空");
        }
        try {
            byte[] iv = new byte[IV_LEN];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey(), new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + encrypted.length);
            buffer.put(iv);
            buffer.put(encrypted);
            return Base64.getEncoder().encodeToString(buffer.array());
        } catch (Exception ex) {
            throw new IllegalStateException("API Key 加密失败", ex);
        }
    }

    public String decrypt(String cipherText) {
        if (!StringUtils.hasText(cipherText)) {
            return "";
        }
        try {
            byte[] all = Base64.getDecoder().decode(cipherText);
            if (all.length <= IV_LEN) {
                throw new IllegalArgumentException("密文过短");
            }
            byte[] iv = new byte[IV_LEN];
            byte[] encrypted = new byte[all.length - IV_LEN];
            System.arraycopy(all, 0, iv, 0, IV_LEN);
            System.arraycopy(all, IV_LEN, encrypted, 0, encrypted.length);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("API Key 解密失败", ex);
        }
    }

    public static String mask(String plainOrHint) {
        if (!StringUtils.hasText(plainOrHint)) {
            return "";
        }
        String value = plainOrHint.trim();
        if (value.length() <= 4) {
            return "****";
        }
        if (value.length() <= 8) {
            return value.substring(0, 2) + "****";
        }
        return value.substring(0, 3) + "****" + value.substring(value.length() - 4);
    }

    private SecretKeySpec secretKey() {
        String raw = StringUtils.hasText(llmProperties.getCryptoKey())
                ? llmProperties.getCryptoKey().trim()
                : "AiLegalAdvisorDefaultCryptoKey_ChangeMe!";
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] key = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(key, "AES");
        } catch (Exception ex) {
            throw new IllegalStateException("无法派生加密密钥", ex);
        }
    }
}
