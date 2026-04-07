package com.membership.member.service;

import com.membership.auth.domain.entity.LoginHistory;
import com.membership.auth.domain.repository.LoginHistoryRepository;
import com.membership.auth.dto.SignupRequest;
import com.membership.auth.dto.SignupResponse;
import com.membership.auth.service.SessionManagementService;
import com.membership.audit.event.MemberWithdrawnEvent;
import com.membership.audit.event.PasswordChangedEvent;
import com.membership.common.encryption.MaskingUtil;
import com.membership.common.exception.BusinessException;
import com.membership.common.exception.ErrorCode;
import com.membership.common.util.EmailNormalizer;
import com.membership.common.util.PhoneHashUtil;
import com.membership.member.domain.entity.Member;
import com.membership.member.domain.entity.MemberPrivacy;
import com.membership.member.domain.enums.MemberRole;
import com.membership.member.domain.enums.MemberStatus;
import com.membership.member.domain.repository.MemberPrivacyRepository;
import com.membership.member.domain.repository.MemberRepository;
import com.membership.member.dto.ChangePasswordRequest;
import com.membership.member.dto.ChangePasswordResponse;
import com.membership.member.dto.LoginHistoryItemResponse;
import com.membership.member.dto.LoginHistoryPageResponse;
import com.membership.member.dto.MemberProfileResponse;
import com.membership.member.dto.UpdateNicknameRequest;
import com.membership.member.dto.UpdateNicknameResponse;
import com.membership.member.dto.UpdatePrivacyRequest;
import com.membership.member.dto.UpdatePrivacyResponse;
import com.membership.member.dto.WithdrawRequest;
import com.membership.member.dto.WithdrawResponse;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 회원 관리 서비스
 *
 * 회원가입, 정보 조회/수정, 비밀번호 변경, 탈퇴 등 회원 관련 핵심 비즈니스 로직을 처리한다.
 * 모든 메서드는 트랜잭션 내에서 실행되며, 개인정보는 암호화하여 저장한다.
 *
 * 주요 기능:
 * - 회원가입: 이메일/전화번호/닉네임 중복 검증, BCrypt 비밀번호 해싱, AES 개인정보 암호화
 * - 정보 수정: 닉네임 변경, 개인정보 수정, 캐시 무효화
 * - 비밀번호 변경: 현재 비밀번호 확인, 전체 세션 폐기
 * - 회원 탈퇴: 상태 변경, 전체 세션 폐기, 감사 이벤트 발행
 */
@Service
@Transactional
public class MemberService {

    private static final Logger log = LoggerFactory.getLogger(MemberService.class);
    private static final String PASSWORD_PATTERN = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z\\d]).{8,}$";

    private final MemberRepository memberRepository;
    private final MemberPrivacyRepository memberPrivacyRepository;
    private final LoginHistoryRepository loginHistoryRepository;
    private final PasswordEncoder passwordEncoder;
    private final SessionManagementService sessionManagementService;
    private final ApplicationEventPublisher eventPublisher;
    private final MemberCacheService memberCacheService;
    private final EntityManager entityManager;

    public MemberService(
            MemberRepository memberRepository,
            MemberPrivacyRepository memberPrivacyRepository,
            LoginHistoryRepository loginHistoryRepository,
            PasswordEncoder passwordEncoder,
            SessionManagementService sessionManagementService,
            ApplicationEventPublisher eventPublisher,
            MemberCacheService memberCacheService,
            EntityManager entityManager
    ) {
        this.memberRepository = memberRepository;
        this.memberPrivacyRepository = memberPrivacyRepository;
        this.loginHistoryRepository = loginHistoryRepository;
        this.passwordEncoder = passwordEncoder;
        this.sessionManagementService = sessionManagementService;
        this.eventPublisher = eventPublisher;
        this.memberCacheService = memberCacheService;
        this.entityManager = entityManager;
    }

    /**
     * 회원 가입
     *
     * 신규 회원을 등록한다. 이메일, 닉네임, 전화번호의 중복을 검사하고,
     * 비밀번호는 BCrypt로 해싱하며, 개인정보는 AES로 암호화하여 저장한다.
     *
     * 전화번호는 암호화되어 DB 레벨 중복 체크가 불가능하므로,
     * SHA-256 해시를 생성하여 UNIQUE 제약으로 중복을 방지한다.
     */
    public SignupResponse signup(SignupRequest request) {
        // 이메일 정규화 및 중복 확인
        String normalizedEmail = EmailNormalizer.normalize(request.email());
        if (memberRepository.existsByEmail(normalizedEmail)) {
            throw new BusinessException(ErrorCode.MEMBER_001);
        }

        // 닉네임 중복 확인
        if (memberRepository.existsByNickname(request.nickname())) {
            throw new BusinessException(ErrorCode.MEMBER_002);
        }

        // 전화번호 해시 생성 및 중복 확인
        // 암호화된 전화번호는 DB 레벨 중복 체크 불가능하므로 SHA-256 해시 사용
        String phoneHash = PhoneHashUtil.hash(request.phone());
        if (memberPrivacyRepository.existsByPhoneHash(phoneHash)) {
            throw new BusinessException(ErrorCode.MEMBER_010);
        }

        Member member = new Member();
        member.setEmail(normalizedEmail);
        member.setPasswordHash(passwordEncoder.encode(request.password()));
        member.setNickname(request.nickname());
        member.setRole(MemberRole.USER);
        member.setStatus(MemberStatus.ACTIVE);

        MemberPrivacy privacy = new MemberPrivacy();
        privacy.setName(request.name());
        privacy.setPhone(request.phone());
        privacy.setPhoneHash(phoneHash);
        privacy.setBirthDate(request.birthDate().toString());
        member.setPrivacy(privacy);

        try {
            Member savedMember = memberRepository.saveAndFlush(member);
            return new SignupResponse(
                    savedMember.getId(),
                    MaskingUtil.maskEmail(savedMember.getEmail()),
                    savedMember.getNickname()
            );
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            // DB UNIQUE 제약 위반 처리 (동시성 경합)
            String message = e.getMessage() != null ? e.getMessage().toUpperCase() : "";
            if (e.getRootCause() != null) {
                message += " " + e.getRootCause().getMessage().toUpperCase();
            }

            if (message.contains("EMAIL")) {
                throw new BusinessException(ErrorCode.MEMBER_001);
            } else if (message.contains("NICKNAME")) {
                throw new BusinessException(ErrorCode.MEMBER_002);
            } else if (message.contains("PHONE")) {
                throw new BusinessException(ErrorCode.MEMBER_010);
            }

            throw e;
        }
    }

    public MemberProfileResponse getMyProfile(Long userId) {
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_005));
        MemberPrivacy privacy = member.getPrivacy();
        if (privacy == null) {
            throw new BusinessException(ErrorCode.MEMBER_009);
        }

        return new MemberProfileResponse(
                member.getId(),
                MaskingUtil.maskEmail(member.getEmail()),
                member.getNickname(),
                MaskingUtil.maskName(privacy.getName()),
                MaskingUtil.maskPhone(privacy.getPhone()),
                MaskingUtil.maskBirthDate(privacy.getBirthDate()),
                member.getRole().name(),
                member.getStatus().name(),
                member.getCreatedAt()
        );
    }

    public UpdateNicknameResponse updateNickname(Long userId, UpdateNicknameRequest request) {
        Member member = getMember(userId);
        if (!member.getNickname().equals(request.nickname()) && memberRepository.existsByNickname(request.nickname())) {
            throw new BusinessException(ErrorCode.MEMBER_002);
        }
        member.setNickname(request.nickname());
        memberCacheService.evict(userId);
        return new UpdateNicknameResponse(member.getId(), member.getNickname());
    }

    public UpdatePrivacyResponse updatePrivacy(Long userId, UpdatePrivacyRequest request) {
        MemberPrivacy privacy = getMember(userId).getPrivacy();
        if (privacy == null) {
            throw new BusinessException(ErrorCode.MEMBER_009);
        }
        if (request.name() != null) {
            privacy.setName(request.name());
        }
        if (request.phone() != null) {
            privacy.setPhone(request.phone());
        }
        if (request.birthDate() != null) {
            privacy.setBirthDate(request.birthDate().toString());
        }
        return new UpdatePrivacyResponse(
                privacy.getMemberId(),
                MaskingUtil.maskName(privacy.getName()),
                MaskingUtil.maskPhone(privacy.getPhone()),
                MaskingUtil.maskBirthDate(privacy.getBirthDate())
        );
    }

    public ChangePasswordResponse changePassword(Long userId, ChangePasswordRequest request, String ipAddress) {
        Member member = getMember(userId);
        if (!passwordEncoder.matches(request.currentPassword(), member.getPasswordHash())) {
            throw new BusinessException(ErrorCode.MEMBER_008);
        }
        if (!isValidPassword(request.newPassword())) {
            throw new BusinessException(ErrorCode.MEMBER_003);
        }
        if (passwordEncoder.matches(request.newPassword(), member.getPasswordHash())) {
            throw new BusinessException(ErrorCode.MEMBER_004);
        }

        member.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        long revokedSessionCount = sessionManagementService.revokeAllSessions(userId);
        eventPublisher.publishEvent(new PasswordChangedEvent(
                userId,
                member.getRole().name(),
                userId,
                (int) revokedSessionCount,
                ipAddress
        ));
        memberCacheService.evict(userId);
        log.info("Password changed and sessions revoked. userId={}, revokedSessionCount={}", userId, revokedSessionCount);
        return new ChangePasswordResponse("비밀번호가 변경되었습니다. 다시 로그인해 주세요.", revokedSessionCount);
    }

    public WithdrawResponse withdraw(Long userId, WithdrawRequest request, String ipAddress) {
        Member member = getMember(userId);
        if (!passwordEncoder.matches(request.password(), member.getPasswordHash())) {
            throw new BusinessException(ErrorCode.MEMBER_008);
        }
        member.setStatus(MemberStatus.WITHDRAWN);
        member.setWithdrawnAt(java.time.LocalDateTime.now());
        long revokedSessionCount = sessionManagementService.revokeAllSessions(userId);
        eventPublisher.publishEvent(new MemberWithdrawnEvent(
                userId,
                member.getRole().name(),
                userId,
                ipAddress
        ));
        memberCacheService.evict(userId);
        log.info("Member withdrawn and sessions revoked. userId={}, revokedSessionCount={}", userId, revokedSessionCount);
        return new WithdrawResponse("회원 탈퇴가 완료되었습니다.");
    }

    public LoginHistoryPageResponse getMyLoginHistory(Long userId, int page, int size) {
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(Math.max(page, 0), normalizedSize);
        Page<LoginHistory> historyPage = loginHistoryRepository.findByMemberIdOrderByCreatedAtDesc(userId, pageable);

        return new LoginHistoryPageResponse(
                historyPage.getContent().stream()
                        .map(this::toLoginHistoryItemResponse)
                        .toList(),
                historyPage.getNumber(),
                historyPage.getSize(),
                historyPage.getTotalElements(),
                historyPage.getTotalPages()
        );
    }

    private LoginHistoryItemResponse toLoginHistoryItemResponse(LoginHistory loginHistory) {
        return new LoginHistoryItemResponse(
                loginHistory.getId(),
                loginHistory.getResult().name(),
                loginHistory.getIpAddress(),
                loginHistory.getUserAgent(),
                loginHistory.getCreatedAt()
        );
    }

    private Member getMember(Long userId) {
        return memberRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_005));
    }

    private boolean isValidPassword(String password) {
        return password != null && password.matches(PASSWORD_PATTERN);
    }

}
