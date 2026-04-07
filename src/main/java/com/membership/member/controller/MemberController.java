package com.membership.member.controller;

import com.membership.common.model.ApiResponse;
import com.membership.common.ratelimit.RateLimit;
import com.membership.common.util.IpUtils;
import com.membership.member.dto.ChangePasswordRequest;
import com.membership.member.dto.ChangePasswordResponse;
import com.membership.member.dto.LoginHistoryPageResponse;
import com.membership.member.dto.MemberProfileResponse;
import com.membership.member.dto.UpdateNicknameRequest;
import com.membership.member.dto.UpdateNicknameResponse;
import com.membership.member.dto.UpdatePrivacyRequest;
import com.membership.member.dto.UpdatePrivacyResponse;
import com.membership.member.dto.WithdrawRequest;
import com.membership.member.dto.WithdrawResponse;
import com.membership.member.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "회원", description = "회원 정보 조회 및 수정 API")
@RestController
@RequestMapping("/api/v1/members")
/**
 * 로그인 회원 본인 API 담당
 * 타인 데이터 비노출 기준 유지
 */
public class MemberController {

    private final MemberService memberService;

    public MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    /** 마스킹된 본인 프로필 반환용 */
    @Operation(
            summary = "내 프로필 조회",
            description = "로그인한 회원의 프로필 정보를 조회합니다.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @GetMapping("/me")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<MemberProfileResponse>> getMyProfile(@AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(ApiResponse.success(memberService.getMyProfile(userId)));
    }

    /** 닉네임 단독 변경 처리용 */
    @Operation(
            summary = "닉네임 변경",
            description = "로그인한 회원의 닉네임을 변경합니다.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PatchMapping("/me")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<UpdateNicknameResponse>> updateNickname(
            @AuthenticationPrincipal Long userId,
            @Valid @RequestBody UpdateNicknameRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(memberService.updateNickname(userId, request)));
    }

    /** 개인정보 변경 처리용 */
    @Operation(
            summary = "개인정보 변경",
            description = "로그인한 회원의 개인정보(이름, 전화번호, 생년월일)를 변경합니다.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PatchMapping("/me/privacy")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<UpdatePrivacyResponse>> updatePrivacy(
            @AuthenticationPrincipal Long userId,
            @Valid @RequestBody UpdatePrivacyRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(memberService.updatePrivacy(userId, request)));
    }

    /** 비밀번호 변경 및 세션 폐기 처리용 */
    @Operation(
            summary = "비밀번호 변경",
            description = "로그인한 회원의 비밀번호를 변경합니다. 현재 비밀번호 확인이 필요합니다.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PutMapping("/me/password")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<ChangePasswordResponse>> changePassword(
            @AuthenticationPrincipal Long userId,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest httpServletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                memberService.changePassword(userId, request, IpUtils.getClientIp(httpServletRequest))
        ));
    }

    /** 탈퇴 상태 전환 처리용 */
    @Operation(
            summary = "회원 탈퇴",
            description = "로그인한 회원을 탈퇴 처리합니다. 비밀번호 확인이 필요하며, 모든 세션이 무효화됩니다.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PostMapping("/me/withdraw")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<WithdrawResponse>> withdraw(
            @AuthenticationPrincipal Long userId,
            @Valid @RequestBody WithdrawRequest request,
            HttpServletRequest httpServletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                memberService.withdraw(userId, request, IpUtils.getClientIp(httpServletRequest))
        ));
    }

    /** 본인 로그인 이력 조회용 */
    @Operation(
            summary = "로그인 이력 조회",
            description = "로그인한 회원의 로그인 이력을 페이지 단위로 조회합니다.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @GetMapping("/me/login-history")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<LoginHistoryPageResponse>> getMyLoginHistory(
            @AuthenticationPrincipal Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success(memberService.getMyLoginHistory(userId, page, size)));
    }
}
