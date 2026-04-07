package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record SessionListResponse(
        @Schema(example = "1")
        Long memberId,

        @Schema(example = "3")
        int sessionCount,

        List<SessionResponse> sessions
) {
}
