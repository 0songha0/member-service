package com.membership.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record TokenResponse(
        @Schema(example = "eyJhbGciOiJIUzI1NiJ9.access-token-example")
        String accessToken,
        @Schema(example = "eyJhbGciOiJIUzI1NiJ9.refresh-token-example")
        String refreshToken,
        @Schema(example = "Bearer")
        String tokenType,
        @Schema(example = "900")
        long expiresIn
) {
}
