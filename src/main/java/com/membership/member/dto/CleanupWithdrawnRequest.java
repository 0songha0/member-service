package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;

public record CleanupWithdrawnRequest(
        @Schema(description = "보존 기간 (일)", example = "30", defaultValue = "30")
        @Min(value = 1, message = "보존 기간은 최소 1일 이상이어야 합니다")
        Integer retentionDays
) {
    // 기본값 30일
    public CleanupWithdrawnRequest {
        if (retentionDays == null) {
            retentionDays = 30;
        }
    }
}
