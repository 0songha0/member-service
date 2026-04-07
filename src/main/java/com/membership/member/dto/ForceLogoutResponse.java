package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record ForceLogoutResponse(
        @Schema(example = "1")
        Long memberId,
        @Schema(example = "3")
        long revokedSessionCount,
        @Schema(example = "보안 이슈로 인한 강제 로그아웃")
        String reason
) {
}
