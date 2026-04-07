package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record LoginHistoryPageResponse(
        List<LoginHistoryItemResponse> content,
        @Schema(example = "0")
        int page,
        @Schema(example = "20")
        int size,
        @Schema(example = "1")
        long totalElements,
        @Schema(example = "1")
        int totalPages
) {
}
