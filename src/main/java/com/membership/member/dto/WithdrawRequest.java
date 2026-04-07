package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record WithdrawRequest(
        @Schema(example = "Password1!")
        @NotBlank String password
) {
}
