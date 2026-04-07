package com.membership.audit.event;

import java.util.List;

public record MemberSensitiveInfoViewedEvent(
        Long actorId,
        String actorRole,
        Long targetMemberId,
        List<String> viewedFields,
        String ipAddress
) {
}
