package com.membership.member.dto;

import com.membership.member.domain.enums.MemberStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record StatusChangeRequest(
        @Schema(example = "SUSPENDED")
        @NotNull MemberStatus status,
        @Schema(example = "비정상 활동 감지")
        @NotBlank String reason
) {
}
