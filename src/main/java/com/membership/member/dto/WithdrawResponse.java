package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record WithdrawResponse(
        @Schema(example = "회원 탈퇴가 완료되었습니다.")
        String message
) {
}
