package com.membership.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record SignupRequest(
        @NotBlank
        @Email
        @Size(max = 255)
        @Schema(example = "admin@example.com")
        String email,

        @NotBlank
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z\\d]).{8,}$",
                message = "비밀번호는 8자 이상이며 영문 대소문자, 숫자, 특수문자를 각각 1개 이상 포함해야 합니다"
        )
        @Schema(example = "Password1!")
        String password,

        @NotBlank
        @Size(min = 2, max = 20)
        @Pattern(regexp = "^[가-힣a-zA-Z0-9]+$", message = "닉네임은 한글, 영문, 숫자만 사용할 수 있습니다")
        @Schema(example = "admin01")
        String nickname,

        @NotBlank
        @Size(min = 2, max = 50)
        @Schema(example = "관리자")
        String name,

        @NotBlank
        @Pattern(regexp = "^\\d{10,11}$", message = "전화번호는 숫자 10~11자리여야 합니다")
        @Schema(example = "01012345678")
        String phone,

        @NotNull
        @Past
        @Schema(example = "1990-01-15")
        LocalDate birthDate
) {
}
