package com.membership.audit.event;

public record TokenReuseDetectedEvent(
        Long actorId,
        String actorRole,
        Long targetMemberId,
        String detectedJti,
        int revokedSessionCount,
        String ipAddress
) {
}
