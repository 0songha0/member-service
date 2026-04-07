package com.membership.member.dto;

import com.membership.member.domain.enums.MemberRole;
import io.swagger.v3.oas.annotations.media.Schema;

public record RoleChangeResponse(
        @Schema(example = "1")
        Long memberId,
        @Schema(example = "USER")
        MemberRole previousRole,
        @Schema(example = "ADMIN")
        MemberRole currentRole,
        @Schema(example = "CS팀 승인 완료")
        String reason
) {
}
