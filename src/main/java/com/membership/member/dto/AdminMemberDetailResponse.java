package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

public record AdminMemberDetailResponse(
        @Schema(example = "1")
        Long memberId,
        @Schema(example = "us***@example.com")
        String email,
        @Schema(example = "user01")
        String nickname,
        @Schema(example = "홍**")
        String name,
        @Schema(example = "010-****-5678")
        String phone,
        @Schema(example = "1990-**-**")
        String birthDate,
        @Schema(example = "USER")
        String role,
        @Schema(example = "ACTIVE")
        String status,
        @Schema(example = "2026-04-05T17:30:00")
        LocalDateTime lastLoginAt,
        @Schema(example = "2026-04-05T16:00:00")
        LocalDateTime createdAt,
        @Schema(example = "2026-04-05T17:35:00")
        LocalDateTime updatedAt
) {
}
