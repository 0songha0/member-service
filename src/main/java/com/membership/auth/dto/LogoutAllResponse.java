package com.membership.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record LogoutAllResponse(
        @Schema(example = "3")
        long revokedSessionCount
) {
}
