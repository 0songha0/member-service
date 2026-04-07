package com.membership.audit.event;

public record MemberRoleChangedEvent(
        Long actorId,
        String actorRole,
        Long targetMemberId,
        String previousRole,
        String newRole,
        String reason,
        String ipAddress
) {
}
