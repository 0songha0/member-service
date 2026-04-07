package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record UpdatePrivacyResponse(
        @Schema(example = "1")
        Long memberId,
        @Schema(example = "홍**")
        String name,
        @Schema(example = "010-****-5432")
        String phone,
        @Schema(example = "1995-**-**")
        String birthDate
) {
}
