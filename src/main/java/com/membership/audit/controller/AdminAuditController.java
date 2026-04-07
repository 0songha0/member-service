package com.membership.audit.controller;

import com.membership.audit.domain.enums.AuditAction;
import com.membership.audit.dto.AuditLogResponse;
import com.membership.audit.dto.AuditLogSearchCondition;
import com.membership.audit.service.AuditLogService;
import com.membership.common.model.ApiResponse;
import com.membership.common.model.PageResponse;
import com.membership.common.ratelimit.RateLimit;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDateTime;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리자 감사로그", description = "관리자 전용 감사 로그 검색 API")
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
public class AdminAuditController {

    private final AuditLogService auditLogService;

    public AdminAuditController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @Operation(
            summary = "감사 로그 검색",
            description = "action, actorId, targetMemberId, ipAddress, 기간 조건으로 감사 로그를 검색합니다. 필요 권한: AUDIT_LOG_READ",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @GetMapping
    @PreAuthorize("hasAuthority('AUDIT_LOG_READ')")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<PageResponse<AuditLogResponse>>> searchAuditLogs(
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) Long actorId,
            @RequestParam(required = false) Long targetMemberId,
            @RequestParam(required = false) String ipAddress,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success(auditLogService.searchAuditLogs(
                new AuditLogSearchCondition(action, actorId, targetMemberId, ipAddress, startDate, endDate),
                page,
                size
        )));
    }
}
