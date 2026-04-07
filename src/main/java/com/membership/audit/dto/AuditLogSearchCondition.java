package com.membership.audit.dto;

import com.membership.audit.domain.enums.AuditAction;
import java.time.LocalDateTime;

public record AuditLogSearchCondition(
        AuditAction action,
        Long actorId,
        Long targetMemberId,
        String ipAddress,
        LocalDateTime startDate,
        LocalDateTime endDate
) {
}
