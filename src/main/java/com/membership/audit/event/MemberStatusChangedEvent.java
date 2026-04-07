package com.membership.audit.event;

public record MemberStatusChangedEvent(
        Long actorId,
        String actorRole,
        Long targetMemberId,
        String beforeStatus,
        String afterStatus,
        String reason,
        String ipAddress
) {
}
