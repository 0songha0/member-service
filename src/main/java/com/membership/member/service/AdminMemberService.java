package com.membership.member.service;

import com.membership.audit.dto.AuditLogResponse;
import com.membership.audit.event.AccountUnlockedEvent;
import com.membership.audit.event.MemberForceLogoutEvent;
import com.membership.audit.event.MemberRoleChangedEvent;
import com.membership.audit.event.MemberSensitiveInfoViewedEvent;
import com.membership.audit.event.MemberStatusChangedEvent;
import com.membership.audit.service.AuditLogService;
import com.membership.auth.service.LoginAttemptService;
import com.membership.auth.service.SessionManagementService;
import com.membership.common.encryption.MaskingUtil;
import com.membership.common.exception.BusinessException;
import com.membership.common.exception.ErrorCode;
import com.membership.common.model.PageResponse;
import com.membership.member.domain.entity.Member;
import com.membership.member.domain.entity.MemberPrivacy;
import com.membership.member.domain.enums.MemberRole;
import com.membership.member.domain.enums.MemberStatus;
import com.membership.member.domain.repository.MemberPrivacyRepository;
import com.membership.member.domain.repository.MemberQueryRepository;
import com.membership.member.domain.repository.MemberRepository;
import com.membership.member.dto.AdminMemberDetailResponse;
import com.membership.member.dto.AdminMemberListResponse;
import com.membership.member.dto.CleanupWithdrawnResponse;
import com.membership.member.dto.ForceLogoutRequest;
import com.membership.member.dto.ForceLogoutResponse;
import com.membership.member.dto.MemberSearchCondition;
import com.membership.member.dto.MemberSensitiveResponse;
import com.membership.member.dto.RoleChangeRequest;
import com.membership.member.dto.RoleChangeResponse;
import com.membership.member.dto.SessionListResponse;
import com.membership.member.dto.SessionResponse;
import com.membership.member.dto.StatusChangeRequest;
import com.membership.member.dto.StatusChangeResponse;
import com.membership.member.dto.UnlockAccountRequest;
import com.membership.member.dto.UnlockAccountResponse;
import jakarta.transaction.Transactional;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * 관리자 회원 관리 서비스
 *
 * 관리자가 회원을 조회하고 관리하는 기능을 제공한다.
 * 모든 민감한 작업은 감사 로그로 기록된다.
 *
 * 주요 기능:
 * - 회원 조회: 목록 조회(검색/필터/페이징), 상세 조회(마스킹), 민감정보 조회(원본)
 * - 회원 상태 변경: ACTIVE ↔ SUSPENDED, LOCKED → ACTIVE (상태 전이 규칙 검증)
 * - 역할 변경: USER ↔ ADMIN (본인은 변경 불가)
 * - 강제 로그아웃: 특정 회원의 모든 세션 무효화
 * - 계정 잠금 해제: LOCKED → ACTIVE, Redis 로그인 실패 카운트 초기화
 * - 감사 로그 조회: action, actorId, memberId, IP, 기간 등으로 검색
 *
 * 보안:
 * - 민감정보 조회 시 감사 이벤트 발행 (SENSITIVE_INFO_VIEWED)
 * - 상태 변경 시 감사 이벤트 발행 (STATUS_CHANGED)
 * - 역할 변경 시 본인 변경 방지
 */
@Service
@Transactional
public class AdminMemberService {

    private static final Logger log = LoggerFactory.getLogger(AdminMemberService.class);
    private static final Map<MemberStatus, Set<MemberStatus>> ALLOWED_TRANSITIONS = Map.of(
            MemberStatus.ACTIVE, Set.of(MemberStatus.SUSPENDED),
            MemberStatus.SUSPENDED, Set.of(MemberStatus.ACTIVE),
            MemberStatus.LOCKED, Set.of(MemberStatus.ACTIVE),
            MemberStatus.DORMANT, Set.of(MemberStatus.ACTIVE)
    );

    private final MemberRepository memberRepository;
    private final MemberPrivacyRepository memberPrivacyRepository;
    private final MemberQueryRepository memberQueryRepository;
    private final SessionManagementService sessionManagementService;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;
    private final MemberCacheService memberCacheService;
    private final LoginAttemptService loginAttemptService;

    @Value("${member.withdrawal-retention-days:30}")
    private int withdrawalRetentionDays;

    public AdminMemberService(
            MemberRepository memberRepository,
            MemberPrivacyRepository memberPrivacyRepository,
            MemberQueryRepository memberQueryRepository,
            SessionManagementService sessionManagementService,
            AuditLogService auditLogService,
            ApplicationEventPublisher eventPublisher,
            MemberCacheService memberCacheService,
            LoginAttemptService loginAttemptService
    ) {
        this.memberRepository = memberRepository;
        this.memberPrivacyRepository = memberPrivacyRepository;
        this.memberQueryRepository = memberQueryRepository;
        this.sessionManagementService = sessionManagementService;
        this.auditLogService = auditLogService;
        this.eventPublisher = eventPublisher;
        this.memberCacheService = memberCacheService;
        this.loginAttemptService = loginAttemptService;
    }

    public PageResponse<AdminMemberListResponse> getMembers(
            MemberSearchCondition condition,
            int page,
            int size,
            String sort
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), parseSort(sort));
        Page<AdminMemberListResponse> resultPage = memberQueryRepository.searchMembers(condition, pageable)
                .map(this::toListResponse);
        return PageResponse.from(resultPage);
    }

    public AdminMemberDetailResponse getMemberDetail(Long memberId) {
        Member member = getMember(memberId);
        // 비민감 상세 조회 캐시 적재 처리
        if (memberCacheService.get(memberId).isEmpty()) {
            memberCacheService.put(memberId, new MemberCacheService.MemberCacheData(
                    member.getId(),
                    member.getNickname(),
                    member.getRole().name(),
                    member.getStatus().name(),
                    member.getCreatedAt()
            ));
        }
        MemberPrivacy privacy = requirePrivacy(member);
        return new AdminMemberDetailResponse(
                member.getId(),
                MaskingUtil.maskEmail(member.getEmail()),
                member.getNickname(),
                MaskingUtil.maskName(privacy.getName()),
                MaskingUtil.maskPhone(privacy.getPhone()),
                MaskingUtil.maskBirthDate(privacy.getBirthDate()),
                member.getRole().name(),
                member.getStatus().name(),
                member.getLastLoginAt(),
                member.getCreatedAt(),
                member.getUpdatedAt()
        );
    }

    public MemberSensitiveResponse getMemberSensitive(Long memberId, Long adminId, String ipAddress) {
        Member member = getMember(memberId);
        MemberPrivacy privacy = requirePrivacy(member);

        // 민감정보 조회 감사 이벤트 발행 처리
        eventPublisher.publishEvent(new MemberSensitiveInfoViewedEvent(
                adminId,
                "ADMIN",
                memberId,
                List.of("name", "phone", "birthDate"),
                ipAddress
        ));
        log.warn("Sensitive member data viewed. adminId={}, memberId={}", adminId, memberId);

        return new MemberSensitiveResponse(
                member.getId(),
                member.getEmail(),
                privacy.getName(),
                privacy.getPhone(),
                privacy.getBirthDate()
        );
    }

    public StatusChangeResponse changeStatus(Long memberId, Long adminId, StatusChangeRequest request, String ipAddress) {
        Member member = getMember(memberId);
        if (member.getStatus() == MemberStatus.WITHDRAWN) {
            throw new BusinessException(ErrorCode.MEMBER_007);
        }

        MemberStatus beforeStatus = member.getStatus();
        validateTransition(beforeStatus, request.status());

        member.setStatus(request.status());
        if (beforeStatus == MemberStatus.LOCKED && request.status() == MemberStatus.ACTIVE) {
            member.setLockedUntil(null);
        }
        // 정지 시 기존 세션 즉시 차단 처리
        if (beforeStatus == MemberStatus.ACTIVE && request.status() == MemberStatus.SUSPENDED) {
            sessionManagementService.revokeAllSessions(memberId);
        }
        memberCacheService.evict(memberId);

        eventPublisher.publishEvent(new MemberStatusChangedEvent(
                adminId,
                "ADMIN",
                memberId,
                beforeStatus.name(),
                request.status().name(),
                request.reason(),
                ipAddress
        ));
        log.warn("Member status changed. adminId={}, memberId={}, before={}, after={}",
                adminId, memberId, beforeStatus, request.status());

        return new StatusChangeResponse(
                member.getId(),
                beforeStatus.name(),
                member.getStatus().name(),
                request.reason(),
                member.getUpdatedAt()
        );
    }

    public RoleChangeResponse changeRole(Long memberId, Long actorId, RoleChangeRequest request, String ipAddress) {
        Member member = getMember(memberId);
        // 자기 역할 변경 차단 처리
        if (memberId.equals(actorId)) {
            throw new BusinessException(ErrorCode.COMMON_003);
        }

        MemberRole previousRole = member.getRole();
        member.changeRole(request.role());
        memberCacheService.evict(memberId);

        eventPublisher.publishEvent(new MemberRoleChangedEvent(
                actorId,
                "ADMIN",
                memberId,
                previousRole.name(),
                request.role().name(),
                request.reason(),
                ipAddress
        ));
        log.warn("Member role changed. adminId={}, memberId={}, before={}, after={}",
                actorId, memberId, previousRole, request.role());

        return new RoleChangeResponse(memberId, previousRole, request.role(), request.reason());
    }

    public ForceLogoutResponse forceLogout(Long memberId, Long actorId, ForceLogoutRequest request, String ipAddress) {
        getMember(memberId);
        // Redis refresh 세션 일괄 정리 처리
        long revokedSessionCount = sessionManagementService.revokeAllSessions(memberId);

        eventPublisher.publishEvent(new MemberForceLogoutEvent(
                actorId,
                "ADMIN",
                memberId,
                revokedSessionCount,
                request.reason(),
                ipAddress
        ));
        log.warn("Member force logout. adminId={}, memberId={}, revokedSessionCount={}",
                actorId, memberId, revokedSessionCount);

        return new ForceLogoutResponse(memberId, revokedSessionCount, request.reason());
    }

    public UnlockAccountResponse unlockAccount(
            Long memberId,
            Long actorId,
            UnlockAccountRequest request,
            String ipAddress
    ) {
        Member member = getMember(memberId);
        if (member.getStatus() != MemberStatus.LOCKED) {
            throw new BusinessException(ErrorCode.MEMBER_006);
        }

        member.unlock();
        // 잠금 해제와 Redis 실패 카운트 초기화 동시 처리
        loginAttemptService.resetFailCount(member.getEmail());
        memberCacheService.evict(memberId);

        eventPublisher.publishEvent(new AccountUnlockedEvent(
                actorId,
                "ADMIN",
                memberId,
                request.reason(),
                ipAddress
        ));
        log.warn("Member account unlocked. adminId={}, memberId={}", actorId, memberId);

        return new UnlockAccountResponse(memberId, member.getStatus().name(), request.reason());
    }

    public PageResponse<AuditLogResponse> getAuditLogs(
            Long memberId,
            String action,
            LocalDateTime startDate,
            LocalDateTime endDate,
            int page,
            int size
    ) {
        return auditLogService.getAuditLogs(memberId, action, startDate, endDate, page, size);
    }

    private AdminMemberListResponse toListResponse(Member member) {
        MemberPrivacy privacy = member.getPrivacy();
        return new AdminMemberListResponse(
                member.getId(),
                MaskingUtil.maskEmail(member.getEmail()),
                member.getNickname(),
                privacy == null ? null : MaskingUtil.maskName(privacy.getName()),
                member.getRole().name(),
                member.getStatus().name(),
                member.getLastLoginAt(),
                member.getCreatedAt()
        );
    }

    public SessionListResponse getUserSessions(Long memberId) {
        Member member = getMember(memberId);

        Set<String> sessionJtis = sessionManagementService.getUserSessions(memberId);

        List<SessionResponse> sessions = sessionJtis.stream()
                .map(jti -> {
                    SessionManagementService.RefreshTokenMetadata metadata =
                            sessionManagementService.getSessionMetadata(jti);
                    if (metadata == null) {
                        sessionManagementService.removeSessionReference(jti, memberId);
                        return null;
                    }
                    return new SessionResponse(jti, metadata.expiresAt());
                })
                .filter(session -> session != null)
                .toList();

        return new SessionListResponse(
                memberId,
                sessions.size(),
                sessions
        );
    }

    /**
     * 탈퇴 후 일정 기간 경과한 회원의 개인정보 파기
     *
     * @param retentionDays 보존 기간 (null이면 기본값 30일)
     * @return 파기된 회원 수
     */
    public CleanupWithdrawnResponse cleanupWithdrawnMembers(Integer retentionDays) {
        int days = (retentionDays != null) ? retentionDays : withdrawalRetentionDays;
        LocalDateTime threshold = LocalDateTime.now().minusDays(days);

        // 파기 대상 조회 (WITHDRAWN 상태이고 withdrawn_at이 기준일 이전)
        List<Member> expiredMembers = memberRepository
                .findByStatusAndWithdrawnAtBefore(MemberStatus.WITHDRAWN, threshold);

        log.info("Found {} expired withdrawn members (threshold: {})",
                 expiredMembers.size(), threshold);

        for (Member member : expiredMembers) {
            // 1. 개인정보 삭제 (member_privacy)
            memberPrivacyRepository.deleteById(member.getId());

            // 2. 회원 정보 익명화 (member)
            member.anonymize();

            // 3. 캐시 무효화 (혹시 남아있을 수 있음)
            memberCacheService.evict(member.getId());

            log.info("Deleted member privacy and anonymized member. memberId={}, withdrawnAt={}",
                     member.getId(), member.getWithdrawnAt());
        }

        String message = String.format("%d명의 탈퇴 회원 개인정보가 파기되었습니다.", expiredMembers.size());

        return new CleanupWithdrawnResponse(
                expiredMembers.size(),
                threshold.toString(),
                message
        );
    }

    private void validateTransition(MemberStatus beforeStatus, MemberStatus afterStatus) {
        if (beforeStatus == afterStatus) {
            return;
        }
        Set<MemberStatus> allowedStatuses = ALLOWED_TRANSITIONS.getOrDefault(beforeStatus, Set.of());
        if (!allowedStatuses.contains(afterStatus)) {
            throw new BusinessException(ErrorCode.MEMBER_006);
        }
    }

    private Member getMember(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_005));
    }

    private MemberPrivacy requirePrivacy(Member member) {
        if (member.getPrivacy() == null) {
            throw new BusinessException(ErrorCode.MEMBER_009);
        }
        return member.getPrivacy();
    }

    private Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        String[] tokens = sort.split(",", 2);
        String property = switch (tokens[0]) {
            case "lastLoginAt", "nickname", "createdAt" -> tokens[0];
            default -> "createdAt";
        };
        Sort.Direction direction = tokens.length > 1 && "asc".equalsIgnoreCase(tokens[1])
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;
        return Sort.by(direction, property);
    }
}
