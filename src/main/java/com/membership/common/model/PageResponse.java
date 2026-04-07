package com.membership.common.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.data.domain.Page;

public record PageResponse<T>(
        @Schema(description = "현재 페이지 데이터 목록")
        List<T> content,
        @Schema(example = "0")
        int page,
        @Schema(example = "20")
        int size,
        @Schema(example = "1")
        long totalElements,
        @Schema(example = "1")
        int totalPages
) {
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
