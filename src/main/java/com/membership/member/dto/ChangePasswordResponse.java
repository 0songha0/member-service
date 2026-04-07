package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record ChangePasswordResponse(
        @Schema(example = "비밀번호가 변경되었습니다. 다시 로그인해 주세요.")
        String message,
        @Schema(example = "3")
        long revokedSessionCount
) {
}
