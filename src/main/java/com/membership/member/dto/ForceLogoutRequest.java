package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record ForceLogoutRequest(
        @Schema(example = "보안 이슈로 인한 강제 로그아웃", description = "강제 로그아웃 사유")
        @NotBlank String reason
) {
}
