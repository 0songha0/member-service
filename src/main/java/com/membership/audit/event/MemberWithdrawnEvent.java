package com.membership.audit.event;

public record MemberWithdrawnEvent(
        Long actorId,
        String actorRole,
        Long targetMemberId,
        String ipAddress
) {
}
