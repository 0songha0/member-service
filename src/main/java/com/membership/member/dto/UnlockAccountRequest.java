package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record UnlockAccountRequest(
        @Schema(example = "본인 확인 완료", description = "잠금 해제 사유")
        @NotBlank String reason
) {
}
