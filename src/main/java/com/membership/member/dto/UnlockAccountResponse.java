package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record UnlockAccountResponse(
        @Schema(example = "1")
        Long memberId,
        @Schema(example = "ACTIVE")
        String status,
        @Schema(example = "본인 확인 완료")
        String reason
) {
}
