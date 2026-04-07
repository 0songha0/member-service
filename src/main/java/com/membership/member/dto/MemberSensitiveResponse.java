package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record MemberSensitiveResponse(
        @Schema(example = "1")
        Long memberId,
        @Schema(example = "user01@example.com")
        String email,
        @Schema(example = "홍길동")
        String name,
        @Schema(example = "01012345678")
        String phone,
        @Schema(example = "1990-01-15")
        String birthDate
) {
}
