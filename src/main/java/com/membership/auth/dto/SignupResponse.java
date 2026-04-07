package com.membership.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record SignupResponse(
        @Schema(example = "1")
        Long memberId,
        @Schema(example = "ad***@example.com")
        String email,
        @Schema(example = "admin01")
        String nickname
) {
}
