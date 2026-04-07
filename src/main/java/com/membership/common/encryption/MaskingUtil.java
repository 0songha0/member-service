package com.membership.common.encryption;

public final class MaskingUtil {

    private MaskingUtil() {
    }

    public static String maskName(String name) {
        if (name == null) {
            return null;
        }
        if (name.length() <= 1) {
            return "*";
        }
        return name.charAt(0) + "*".repeat(name.length() - 1);
    }

    public static String maskPhone(String phone) {
        if (phone == null) {
            return null;
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() < 7) {
            return "*".repeat(digits.length());
        }
        String prefix = digits.substring(0, Math.min(3, digits.length()));
        String suffix = digits.substring(digits.length() - 4);
        return prefix + "-****-" + suffix;
    }

    public static String maskEmail(String email) {
        if (email == null) {
            return null;
        }
        String[] parts = email.split("@", 2);
        if (parts.length != 2) {
            return "***";
        }
        String localPart = parts[0];
        String domain = parts[1];
        if (localPart.length() <= 2) {
            return "*@" + domain;
        }
        return localPart.substring(0, 2) + "***@" + domain;
    }

    public static String maskBirthDate(String birthDate) {
        if (birthDate == null) {
            return null;
        }
        if (birthDate.length() >= 4) {
            return birthDate.substring(0, 4) + "-**-**";
        }
        return "****-**-**";
    }
}
