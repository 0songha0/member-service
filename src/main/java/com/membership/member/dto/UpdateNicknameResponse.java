package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record UpdateNicknameResponse(
        @Schema(example = "1")
        Long memberId,
        @Schema(example = "newnick01")
        String nickname
) {
}
