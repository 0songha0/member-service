package com.membership.audit.event;

public record MemberForceLogoutEvent(
        Long actorId,
        String actorRole,
        Long targetMemberId,
        long revokedSessionCount,
        String reason,
        String ipAddress
) {
}
