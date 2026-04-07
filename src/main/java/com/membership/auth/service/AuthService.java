package com.membership.auth.service;

import com.membership.auth.domain.enums.LoginResult;
import com.membership.auth.dto.LoginRequest;
import com.membership.auth.dto.LogoutAllResponse;
import com.membership.auth.dto.TokenResponse;
import com.membership.audit.event.TokenReuseDetectedEvent;
import com.membership.common.exception.BusinessException;
import com.membership.common.exception.ErrorCode;
import com.membership.common.security.JwtProvider;
import com.membership.common.util.EmailNormalizer;
import com.membership.member.domain.entity.Member;
import com.membership.member.domain.enums.MemberRole;
import com.membership.member.domain.enums.MemberStatus;
import com.membership.member.domain.repository.MemberRepository;
import jakarta.transaction.Transactional;
import java.time.LocalDateTime;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 인증 서비스
 *
 * 로그인, 로그아웃, 토큰 재발급 등 인증 관련 비즈니스 로직을 처리한다.
 *
 * 주요 기능:
 * - 로그인: 이메일/비밀번호 검증, 계정 상태 확인, 로그인 실패 카운팅
 * - 토큰 재발급: Refresh Token Rotation, 재사용 감지, Redis Lua Script로 Race Condition 대응
 * - 로그아웃: 현재 세션 무효화, 전체 세션 무효화
 * - 계정 잠금: 로그인 5회 실패 시 30분간 잠금
 * - 휴면 해제: 로그인 시 DORMANT → ACTIVE 자동 전환
 *
 * 보안 기능:
 * - 로그인 실패 카운트: Redis 기반, TTL 30분
 * - Refresh Token 재사용 감지: 전체 세션 폐기 + 감사 로그
 * - 로그인 이력 기록: 성공/실패 모두 기록 (보안 분석용)
 */
@Service
@Transactional
public class AuthService {

    private static final String REFRESH_TOKEN_TYPE = "refresh";
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final MemberRepository memberRepository;
    private final LoginHistoryService loginHistoryService;
    private final LoginAttemptService loginAttemptService;
    private final JwtProvider jwtProvider;
    private final PasswordEncoder passwordEncoder;
    private final TokenRotationService tokenRotationService;
    private final SessionManagementService sessionManagementService;
    private final ApplicationEventPublisher eventPublisher;
    private final long accessTokenExpiry;
    private final long lockDurationMinutes;

    public AuthService(
            MemberRepository memberRepository,
            LoginHistoryService loginHistoryService,
            LoginAttemptService loginAttemptService,
            JwtProvider jwtProvider,
            PasswordEncoder passwordEncoder,
            TokenRotationService tokenRotationService,
            SessionManagementService sessionManagementService,
            ApplicationEventPublisher eventPublisher,
            @Value("${jwt.access-token-expiry}") long accessTokenExpiry,
            @Value("${member.lock-duration-minutes}") long lockDurationMinutes
    ) {
        this.memberRepository = memberRepository;
        this.loginHistoryService = loginHistoryService;
        this.loginAttemptService = loginAttemptService;
        this.jwtProvider = jwtProvider;
        this.passwordEncoder = passwordEncoder;
        this.tokenRotationService = tokenRotationService;
        this.sessionManagementService = sessionManagementService;
        this.eventPublisher = eventPublisher;
        this.accessTokenExpiry = accessTokenExpiry;
        this.lockDurationMinutes = lockDurationMinutes;
    }

    public TokenResponse login(LoginRequest request, String ipAddress, String userAgent) {
        String normalizedEmail = EmailNormalizer.normalize(request.email());
        log.info("Login attempt. email={}, ip={}", normalizedEmail, ipAddress);
        Member member = memberRepository.findByEmail(normalizedEmail).orElse(null);

        if (member == null) {
            loginHistoryService.saveLoginHistory(null, normalizedEmail, LoginResult.FAIL_NOT_FOUND, ipAddress, userAgent);
            throw new BusinessException(ErrorCode.AUTH_001);
        }

        validateStatusForLogin(member, normalizedEmail, ipAddress, userAgent);

        if (loginAttemptService.isBlocked(normalizedEmail)) {
            loginHistoryService.lockMember(member.getId(), lockDurationMinutes);
            loginHistoryService.saveLoginHistory(member.getId(), normalizedEmail, LoginResult.FAIL_LOCKED, ipAddress, userAgent);
            throw new BusinessException(ErrorCode.AUTH_002);
        }

        if (!passwordEncoder.matches(request.password(), member.getPasswordHash())) {
            loginAttemptService.increaseFailCount(normalizedEmail);
            loginHistoryService.saveLoginHistory(member.getId(), normalizedEmail, LoginResult.FAIL_PASSWORD, ipAddress, userAgent);
            throw new BusinessException(ErrorCode.AUTH_001);
        }

        loginAttemptService.resetFailCount(normalizedEmail);
        if (member.getStatus() == MemberStatus.DORMANT) {
            member.setStatus(MemberStatus.ACTIVE);
        }
        member.setLastLoginAt(LocalDateTime.now());

        TokenResponse tokenResponse = issueTokens(member.getId(), member.getRole());
        loginHistoryService.saveLoginHistory(member.getId(), normalizedEmail, LoginResult.SUCCESS, ipAddress, userAgent);
        log.info("Login success. userId={}, ip={}", member.getId(), ipAddress);
        return tokenResponse;
    }

    public TokenResponse reissue(String refreshToken, String ipAddress) {
        validateRefreshToken(refreshToken);

        Long userId = jwtProvider.getUserId(refreshToken);
        log.info("Token reissue attempt. userId={}", userId);
        String jti = jwtProvider.getJti(refreshToken);
        String metadataJson = tokenRotationService.getAndDeleteRefreshToken(jti);

        if (metadataJson == null) {
            log.warn("Refresh token reuse detected. userId={}, jti={}", userId, jti);
            int revokedSessionCount = (int) sessionManagementService.revokeAllSessions(userId);
            eventPublisher.publishEvent(new TokenReuseDetectedEvent(
                    userId,
                    "USER",
                    userId,
                    jti,
                    revokedSessionCount,
                    ipAddress
            ));
            throw new BusinessException(ErrorCode.AUTH_007);
        }

        SessionManagementService.RefreshTokenMetadata metadata = sessionManagementService.deserializeMetadata(metadataJson);
        if (!Objects.equals(userId, metadata.userId())) {
            throw new BusinessException(ErrorCode.AUTH_005);
        }

        sessionManagementService.removeSessionReference(jti, userId);
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_005));

        log.info("Token reissue success. userId={}", userId);
        return issueTokens(member.getId(), member.getRole());
    }

    public void logout(Long userId, String refreshToken) {
        validateRefreshToken(refreshToken);
        Long refreshTokenUserId = jwtProvider.getUserId(refreshToken);
        if (!Objects.equals(userId, refreshTokenUserId)) {
            throw new BusinessException(ErrorCode.AUTH_005);
        }

        String jti = jwtProvider.getJti(refreshToken);
        sessionManagementService.deleteRefreshToken(jti, userId);
        log.info("Logout success. userId={}, jti={}", userId, jti);
    }

    public LogoutAllResponse logoutAll(Long userId) {
        long revokedSessionCount = sessionManagementService.revokeAllSessions(userId);
        log.warn("Logout all sessions. userId={}, revokedSessionCount={}", userId, revokedSessionCount);
        return new LogoutAllResponse(revokedSessionCount);
    }

    public long revokeAllSessionsForUser(Long userId) {
        return sessionManagementService.revokeAllSessions(userId);
    }

    private TokenResponse issueTokens(Long userId, MemberRole role) {
        String accessToken = jwtProvider.createAccessToken(userId, role);
        String refreshToken = jwtProvider.createRefreshToken(userId);
        sessionManagementService.saveRefreshToken(refreshToken, userId);
        return new TokenResponse(accessToken, refreshToken, "Bearer", accessTokenExpiry);
    }

    private void validateStatusForLogin(Member member, String email, String ipAddress, String userAgent) {
        if (member.getStatus() == MemberStatus.WITHDRAWN) {
            loginHistoryService.saveLoginHistory(member.getId(), email, LoginResult.FAIL_WITHDRAWN, ipAddress, userAgent);
            throw new BusinessException(ErrorCode.AUTH_003);
        }
        if (member.getStatus() == MemberStatus.SUSPENDED) {
            loginHistoryService.saveLoginHistory(member.getId(), email, LoginResult.FAIL_SUSPENDED, ipAddress, userAgent);
            throw new BusinessException(ErrorCode.AUTH_004);
        }
        if (member.getStatus() == MemberStatus.LOCKED) {
            if (member.getLockedUntil() != null && member.getLockedUntil().isBefore(LocalDateTime.now())) {
                member.setStatus(MemberStatus.ACTIVE);
                member.setLockedUntil(null);
                return;
            }
            loginHistoryService.saveLoginHistory(member.getId(), email, LoginResult.FAIL_LOCKED, ipAddress, userAgent);
            throw new BusinessException(ErrorCode.AUTH_002);
        }
    }

    private void validateRefreshToken(String refreshToken) {
        try {
            if (!REFRESH_TOKEN_TYPE.equals(jwtProvider.getTokenType(refreshToken))) {
                throw new BusinessException(ErrorCode.AUTH_005);
            }
            if (jwtProvider.isExpired(refreshToken)) {
                throw new BusinessException(ErrorCode.AUTH_006);
            }
            if (!jwtProvider.validateToken(refreshToken)) {
                throw new BusinessException(ErrorCode.AUTH_005);
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.AUTH_005);
        }
    }

}
