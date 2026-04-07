package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

public record MemberProfileResponse(
        @Schema(example = "1")
        Long memberId,
        @Schema(example = "ad***@example.com")
        String email,
        @Schema(example = "admin01")
        String nickname,
        @Schema(example = "관**")
        String name,
        @Schema(example = "010-****-5678")
        String phone,
        @Schema(example = "1990-**-**")
        String birthDate,
        @Schema(example = "ADMIN")
        String role,
        @Schema(example = "ACTIVE")
        String status,
        @Schema(example = "2026-04-05T17:30:00")
        LocalDateTime createdAt
) {
}
