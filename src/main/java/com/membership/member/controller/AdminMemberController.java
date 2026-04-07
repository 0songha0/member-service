package com.membership.member.controller;

import com.membership.audit.dto.AuditLogResponse;
import com.membership.common.model.ApiResponse;
import com.membership.common.model.PageResponse;
import com.membership.common.ratelimit.RateLimit;
import com.membership.common.util.IpUtils;
import com.membership.member.domain.enums.MemberRole;
import com.membership.member.domain.enums.MemberStatus;
import com.membership.member.dto.AdminMemberDetailResponse;
import com.membership.member.dto.AdminMemberListResponse;
import com.membership.member.dto.CleanupWithdrawnRequest;
import com.membership.member.dto.CleanupWithdrawnResponse;
import com.membership.member.dto.ForceLogoutRequest;
import com.membership.member.dto.ForceLogoutResponse;
import com.membership.member.dto.MemberSearchCondition;
import com.membership.member.dto.MemberSensitiveResponse;
import com.membership.member.dto.RoleChangeRequest;
import com.membership.member.dto.RoleChangeResponse;
import com.membership.member.dto.SessionListResponse;
import com.membership.member.dto.StatusChangeRequest;
import com.membership.member.dto.StatusChangeResponse;
import com.membership.member.dto.UnlockAccountRequest;
import com.membership.member.dto.UnlockAccountResponse;
import com.membership.member.service.AdminMemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리자", description = "관리자 전용 회원 관리 API (권한 필요)")
@RestController
@RequestMapping("/api/v1/admin/members")
public class AdminMemberController {

    private final AdminMemberService adminMemberService;

    public AdminMemberController(AdminMemberService adminMemberService) {
        this.adminMemberService = adminMemberService;
    }

    @Operation(
            summary = "회원 목록 조회",
            description = "관리자가 회원 목록을 조회합니다. 다양한 조건으로 검색 및 필터링이 가능합니다. 필요 권한: MEMBER_READ",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @GetMapping
    @PreAuthorize("hasAuthority('MEMBER_READ')")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<PageResponse<AdminMemberListResponse>>> getMembers(
            @RequestParam(required = false) MemberStatus status,
            @RequestParam(required = false) MemberRole role,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String nickname,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort
    ) {
        return ResponseEntity.ok(ApiResponse.success(adminMemberService.getMembers(
                new MemberSearchCondition(status, role, email, nickname, startDate, endDate),
                page,
                size,
                sort
        )));
    }

    @Operation(
            summary = "회원 상세 조회",
            description = "관리자가 특정 회원의 상세 정보를 조회합니다. 필요 권한: MEMBER_READ",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @GetMapping("/{memberId}")
    @PreAuthorize("hasAuthority('MEMBER_READ')")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<AdminMemberDetailResponse>> getMemberDetail(@PathVariable Long memberId) {
        return ResponseEntity.ok(ApiResponse.success(adminMemberService.getMemberDetail(memberId)));
    }

    @Operation(
            summary = "회원 민감정보 조회",
            description = "관리자가 특정 회원의 민감정보(이름, 전화번호, 생년월일)를 조회합니다. 감사 로그가 기록됩니다. 필요 권한: MEMBER_SENSITIVE_READ",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @GetMapping("/{memberId}/sensitive")
    @PreAuthorize("hasAuthority('MEMBER_SENSITIVE_READ')")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<MemberSensitiveResponse>> getMemberSensitive(
            @PathVariable Long memberId,
            @AuthenticationPrincipal Long adminId,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                adminMemberService.getMemberSensitive(memberId, adminId, IpUtils.getClientIp(request))
        ));
    }

    @Operation(
            summary = "회원 상태 변경",
            description = "관리자가 특정 회원의 상태(ACTIVE, SUSPENDED, WITHDRAWN)를 변경합니다. 감사 로그가 기록됩니다. 필요 권한: MEMBER_STATUS_CHANGE",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PatchMapping("/{memberId}/status")
    @PreAuthorize("hasAuthority('MEMBER_STATUS_CHANGE')")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<StatusChangeResponse>> changeStatus(
            @PathVariable Long memberId,
            @AuthenticationPrincipal Long adminId,
            @Valid @RequestBody StatusChangeRequest request,
            HttpServletRequest httpServletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                adminMemberService.changeStatus(memberId, adminId, request, IpUtils.getClientIp(httpServletRequest))
        ));
    }

    @Operation(
            summary = "회원 역할 변경",
            description = "기존 회원의 역할을 USER 또는 ADMIN으로 변경합니다. 감사 로그가 기록됩니다. 필요 권한: MEMBER_ROLE_CHANGE",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PatchMapping("/{memberId}/role")
    @PreAuthorize("hasAuthority('MEMBER_ROLE_CHANGE')")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<RoleChangeResponse>> changeRole(
            @PathVariable Long memberId,
            @AuthenticationPrincipal Long adminId,
            @Valid @RequestBody RoleChangeRequest request,
            HttpServletRequest httpServletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                adminMemberService.changeRole(memberId, adminId, request, IpUtils.getClientIp(httpServletRequest))
        ));
    }

    @Operation(
            summary = "강제 로그아웃",
            description = "특정 회원의 모든 세션을 강제로 종료합니다. 감사 로그가 기록됩니다. 필요 권한: MEMBER_SESSION_MANAGE",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PostMapping("/{memberId}/force-logout")
    @PreAuthorize("hasAuthority('MEMBER_SESSION_MANAGE')")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<ForceLogoutResponse>> forceLogout(
            @PathVariable Long memberId,
            @AuthenticationPrincipal Long adminId,
            @Valid @RequestBody ForceLogoutRequest request,
            HttpServletRequest httpServletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                adminMemberService.forceLogout(memberId, adminId, request, IpUtils.getClientIp(httpServletRequest))
        ));
    }

    @Operation(
            summary = "계정 잠금 해제",
            description = "LOCKED 상태의 회원 계정을 ACTIVE로 전환하고 로그인 실패 카운트를 초기화합니다. 감사 로그가 기록됩니다. 필요 권한: MEMBER_STATUS_CHANGE",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PostMapping("/{memberId}/unlock")
    @PreAuthorize("hasAuthority('MEMBER_STATUS_CHANGE')")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<UnlockAccountResponse>> unlockAccount(
            @PathVariable Long memberId,
            @AuthenticationPrincipal Long adminId,
            @Valid @RequestBody UnlockAccountRequest request,
            HttpServletRequest httpServletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                adminMemberService.unlockAccount(memberId, adminId, request, IpUtils.getClientIp(httpServletRequest))
        ));
    }

    @Operation(
            summary = "회원 활성 세션 조회",
            description = "특정 회원의 활성 세션 목록을 조회합니다. 필요 권한: MEMBER_SESSION_MANAGE",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @GetMapping("/{memberId}/sessions")
    @PreAuthorize("hasAuthority('MEMBER_SESSION_MANAGE')")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<SessionListResponse>> getUserSessions(
            @PathVariable Long memberId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                adminMemberService.getUserSessions(memberId)
        ));
    }

    @Operation(
            summary = "회원 감사 로그 조회",
            description = "관리자가 특정 회원의 감사 로그를 조회합니다. 필요 권한: AUDIT_LOG_READ",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @GetMapping("/{memberId}/audit-logs")
    @PreAuthorize("hasAuthority('AUDIT_LOG_READ')")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<PageResponse<AuditLogResponse>>> getAuditLogs(
            @PathVariable Long memberId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                adminMemberService.getAuditLogs(memberId, action, startDate, endDate, page, size)
        ));
    }

    @Operation(
            summary = "탈퇴 회원 개인정보 파기",
            description = """
                    탈퇴 후 일정 기간(기본 30일) 경과한 회원의 개인정보를 파기합니다.

                    **처리 내용:**
                    - member_privacy 테이블 레코드 삭제
                    - member 테이블 정보 익명화 (email, nickname, password)
                    - 감사 추적을 위해 member 행은 유지

                    **권한**: MEMBER_DELETE

                    **개인정보보호법 제21조 준수**
                    """,
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PostMapping("/cleanup-withdrawn")
    @PreAuthorize("hasAuthority('MEMBER_DELETE')")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<CleanupWithdrawnResponse>> cleanupWithdrawnMembers(
            @Valid @RequestBody(required = false) CleanupWithdrawnRequest request
    ) {
        Integer retentionDays = (request != null) ? request.retentionDays() : null;
        return ResponseEntity.ok(ApiResponse.success(
                adminMemberService.cleanupWithdrawnMembers(retentionDays)
        ));
    }

}
