package com.membership.audit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

public record AuditLogResponse(
        @Schema(example = "1")
        Long id,
        @Schema(example = "99")
        Long actorId,
        @Schema(example = "ADMIN")
        String actorRole,
        @Schema(example = "STATUS_CHANGED")
        String action,
        Object detail,
        @Schema(example = "127.0.0.1")
        String ipAddress,
        @Schema(example = "2026-04-05T17:30:00")
        LocalDateTime createdAt
) {
}
