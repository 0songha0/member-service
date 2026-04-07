package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

public record LoginHistoryItemResponse(
        @Schema(example = "1")
        Long id,
        @Schema(example = "SUCCESS")
        String result,
        @Schema(example = "127.0.0.1")
        String ipAddress,
        @Schema(example = "Mozilla/5.0")
        String userAgent,
        @Schema(example = "2026-04-05T17:30:00")
        LocalDateTime createdAt
) {
}
