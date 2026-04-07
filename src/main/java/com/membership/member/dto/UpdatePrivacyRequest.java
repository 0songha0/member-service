package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record UpdatePrivacyRequest(
        @Schema(example = "홍길동")
        @Size(min = 2, max = 50)
        String name,

        @Schema(example = "01098765432")
        @Pattern(regexp = "^\\d{10,11}$", message = "전화번호는 숫자 10~11자리여야 합니다")
        String phone,

        @Schema(example = "1995-06-20")
        @Past
        LocalDate birthDate
) {
}
