package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record SessionResponse(
        @Schema(example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890")
        String jti,

        @Schema(example = "2024-06-22T10:30:00Z")
        String expiresAt
) {
}
