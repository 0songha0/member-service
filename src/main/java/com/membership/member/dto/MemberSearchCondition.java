package com.membership.member.dto;

import com.membership.member.domain.enums.MemberRole;
import com.membership.member.domain.enums.MemberStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record MemberSearchCondition(
        @Schema(example = "ACTIVE")
        MemberStatus status,
        @Schema(example = "USER")
        MemberRole role,
        @Schema(example = "user01@example.com")
        String email,
        @Schema(example = "user01")
        String nickname,
        @Schema(example = "2026-01-01")
        LocalDate startDate,
        @Schema(example = "2026-04-05")
        LocalDate endDate
) {
}
