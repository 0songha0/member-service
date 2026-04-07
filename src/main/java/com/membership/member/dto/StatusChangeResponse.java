package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

public record StatusChangeResponse(
        @Schema(example = "1")
        Long memberId,
        @Schema(example = "ACTIVE")
        String beforeStatus,
        @Schema(example = "SUSPENDED")
        String afterStatus,
        @Schema(example = "비정상 활동 감지")
        String reason,
        @Schema(example = "2026-04-05T17:30:00")
        LocalDateTime updatedAt
) {
}
