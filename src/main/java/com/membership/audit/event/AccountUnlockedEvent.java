package com.membership.audit.event;

public record AccountUnlockedEvent(
        Long actorId,
        String actorRole,
        Long targetMemberId,
        String reason,
        String ipAddress
) {
}
