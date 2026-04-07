package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record CleanupWithdrawnResponse(
        @Schema(description = "파기된 회원 수", example = "5")
        int deletedCount,

        @Schema(description = "파기 기준 시각", example = "2024-05-07T00:00:00")
        String thresholdDate,

        @Schema(description = "처리 메시지", example = "5명의 탈퇴 회원 개인정보가 파기되었습니다.")
        String message
) {
}
