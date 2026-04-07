package com.membership.common.model;

import io.swagger.v3.oas.annotations.media.Schema;

public record ApiResponse<T>(
        @Schema(example = "true")
        boolean success,
        @Schema(description = "성공 시 응답 데이터, 실패 시 null")
        T data,
        @Schema(description = "실패 시 오류 정보, 성공 시 null")
        ErrorDetail error
) {
    public record ErrorDetail(
            @Schema(example = "AUTH_001")
            String code,
            @Schema(example = "인증에 실패했습니다.")
            String message
    ) {
    }

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(true, data, null);
    }

    public static ApiResponse<Void> error(String code, String message) {
        return new ApiResponse<>(false, null, new ErrorDetail(code, message));
    }
}
