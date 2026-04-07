package com.membership.auth.controller;

import com.membership.auth.dto.LoginRequest;
import com.membership.auth.dto.LogoutAllResponse;
import com.membership.auth.dto.SignupRequest;
import com.membership.auth.dto.SignupResponse;
import com.membership.auth.dto.TokenResponse;
import com.membership.auth.service.AuthService;
import com.membership.common.exception.BusinessException;
import com.membership.common.exception.ErrorCode;
import com.membership.common.model.ApiResponse;
import com.membership.common.ratelimit.RateLimit;
import com.membership.common.util.IpUtils;
import com.membership.member.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Arrays;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "인증", description = "회원가입, 로그인, 토큰 재발급, 로그아웃 API")
@RestController
@RequestMapping("/api/v1/auth")
/**
 * 인증 진입점 API 담당
 * access token 본문, refresh token Cookie 정책 반영
 */
public class AuthController {

    private final MemberService memberService;
    private final AuthService authService;

    public AuthController(MemberService memberService, AuthService authService) {
        this.memberService = memberService;
        this.authService = authService;
    }

    /** 공개 회원가입 처리용 */
    @Operation(
            summary = "회원가입",
            description = "새로운 회원을 등록합니다. Rate Limit: 5회/분 (IP 기반)"
    )
    @PostMapping("/signup")
    @RateLimit(type = "signup")
    public ResponseEntity<ApiResponse<SignupResponse>> signup(@Valid @RequestBody SignupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(memberService.signup(request)));
    }

    /** 로그인 및 refresh Cookie 발급 처리용 */
    @Operation(
            summary = "로그인",
            description = "이메일과 비밀번호로 로그인하여 JWT 토큰을 발급받습니다. Refresh Token은 HttpOnly Cookie로 자동 설정됩니다. Rate Limit: 10회/분 (IP 기반)"
    )
    @PostMapping("/login")
    @RateLimit(type = "login")
    public ResponseEntity<ApiResponse<TokenResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpServletRequest,
            HttpServletResponse httpServletResponse
    ) {
        TokenResponse tokenResponse = authService.login(
                request,
                IpUtils.getClientIp(httpServletRequest),
                httpServletRequest.getHeader(HttpHeaders.USER_AGENT)
        );
        httpServletResponse.addHeader(HttpHeaders.SET_COOKIE, createRefreshTokenCookie(tokenResponse.refreshToken()).toString());
        return ResponseEntity.ok(ApiResponse.success(new TokenResponse(
                tokenResponse.accessToken(),
                null,
                tokenResponse.tokenType(),
                tokenResponse.expiresIn()
        )));
    }

    /** refresh Cookie 기반 재발급 처리용 */
    @Operation(
            summary = "토큰 재발급",
            description = "Refresh Token을 사용하여 새로운 Access Token과 Refresh Token을 발급받습니다. Refresh Token은 Cookie에서 자동으로 추출됩니다."
    )
    @PostMapping("/reissue")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<TokenResponse>> reissue(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        String refreshToken = extractRefreshTokenFromCookie(request);
        if (refreshToken == null) {
            throw new BusinessException(ErrorCode.AUTH_005);
        }

        TokenResponse tokenResponse = authService.reissue(refreshToken, IpUtils.getClientIp(request));
        response.addHeader(HttpHeaders.SET_COOKIE, createRefreshTokenCookie(tokenResponse.refreshToken()).toString());
        return ResponseEntity.ok(ApiResponse.success(new TokenResponse(
                tokenResponse.accessToken(),
                null,
                tokenResponse.tokenType(),
                tokenResponse.expiresIn()
        )));
    }

    /** 현재 세션 로그아웃 처리용 */
    @Operation(
            summary = "로그아웃",
            description = "현재 세션에서 로그아웃합니다. Refresh Token은 자동으로 무효화됩니다."
    )
    @PostMapping("/logout")
    @RateLimit(type = "general")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal Long userId,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        String refreshToken = extractRefreshTokenFromCookie(request);
        if (refreshToken == null) {
            throw new BusinessException(ErrorCode.AUTH_005);
        }

        authService.logout(userId, refreshToken);
        response.addHeader(HttpHeaders.SET_COOKIE, deleteRefreshTokenCookie().toString());
        return ResponseEntity.noContent().build();
    }

    /** 전체 세션 로그아웃 처리용 */
    @Operation(
            summary = "모든 기기에서 로그아웃",
            description = "모든 세션에서 로그아웃하여 발급된 모든 Refresh Token을 무효화합니다."
    )
    @PostMapping("/logout-all")
    @RateLimit(type = "general")
    public ResponseEntity<ApiResponse<LogoutAllResponse>> logoutAll(
            @AuthenticationPrincipal Long userId,
            HttpServletResponse response
    ) {
        response.addHeader(HttpHeaders.SET_COOKIE, deleteRefreshTokenCookie().toString());
        return ResponseEntity.ok(ApiResponse.success(authService.logoutAll(userId)));
    }

    /** refresh Cookie 추출용 */
    private String extractRefreshTokenFromCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        return Arrays.stream(cookies)
                .filter(cookie -> "refreshToken".equals(cookie.getName()))
                .findFirst()
                .map(Cookie::getValue)
                .orElse(null);
    }

    private ResponseCookie createRefreshTokenCookie(String refreshToken) {
        return ResponseCookie.from("refreshToken", refreshToken)
                .httpOnly(true)
                .secure(true)
                .path("/api/v1/auth")
                .sameSite("Strict")
                .maxAge(Duration.ofDays(7))
                .build();
    }

    private ResponseCookie deleteRefreshTokenCookie() {
        return ResponseCookie.from("refreshToken", "")
                .httpOnly(true)
                .secure(true)
                .path("/api/v1/auth")
                .sameSite("Strict")
                .maxAge(Duration.ZERO)
                .build();
    }

}
