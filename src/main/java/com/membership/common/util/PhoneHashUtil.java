package com.membership.common.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 전화번호 해시 유틸리티
 *
 * 전화번호 중복 체크를 위한 SHA-256 해시를 생성한다.
 * 전화번호는 AES로 암호화되어 저장되므로 DB 레벨에서 UNIQUE 제약을 걸 수 없다.
 * (같은 평문이라도 매번 다른 암호문이 생성되기 때문)
 *
 * 해결 방법: 전화번호의 SHA-256 해시를 별도로 저장하여 UNIQUE 제약 적용
 * - 정규화: 숫자만 추출 (하이픈, 공백 제거)
 * - 해시: SHA-256 (단방향, 복호화 불가능)
 * - 출력: 64자 16진수 문자열
 */
public class PhoneHashUtil {

    private PhoneHashUtil() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * 전화번호를 정규화하고 SHA-256 해시를 생성한다.
     */
    public static String hash(String phone) {
        if (phone == null || phone.isBlank()) {
            throw new IllegalArgumentException("Phone number cannot be null or blank");
        }

        String normalized = normalize(phone);
        return sha256(normalized);
    }

    /**
     * 전화번호 정규화 - 숫자만 추출 (하이픈, 공백 등 제거)
     */
    public static String normalize(String phone) {
        return phone.replaceAll("[^0-9]", "");
    }

    // SHA-256 해시 생성
    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not found", e);
        }
    }

    // 바이트 배열을 16진수 문자열로 변환
    private static String bytesToHex(byte[] bytes) {
        StringBuilder result = new StringBuilder();
        for (byte b : bytes) {
            result.append(String.format("%02x", b));
        }
        return result.toString();
    }
}
