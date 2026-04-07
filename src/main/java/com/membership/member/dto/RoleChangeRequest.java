package com.membership.member.dto;

import com.membership.member.domain.enums.MemberRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RoleChangeRequest(
        @Schema(example = "ADMIN", description = "변경할 역할")
        @NotNull MemberRole role,

        @Schema(example = "CS팀 승인 완료", description = "역할 변경 사유")
        @NotBlank String reason
) {
}
