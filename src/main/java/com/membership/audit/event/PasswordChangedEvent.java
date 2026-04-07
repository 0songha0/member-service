package com.membership.audit.event;

public record PasswordChangedEvent(
        Long actorId,
        String actorRole,
        Long targetMemberId,
        int revokedSessionCount,
        String ipAddress
) {
}
