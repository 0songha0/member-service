package com.membership.auth.service;

import com.membership.auth.domain.entity.LoginHistory;
import com.membership.auth.domain.enums.LoginResult;
import com.membership.auth.domain.repository.LoginHistoryRepository;
import com.membership.member.domain.entity.Member;
import com.membership.member.domain.enums.MemberStatus;
import com.membership.member.domain.repository.MemberRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 로그인 이력 저장 및 계정 잠금 처리
 * REQUIRES_NEW 트랜잭션으로 실행하여 호출측 롤백과 무관하게 DB에 반영
 */
@Service
public class LoginHistoryService {

    private static final Logger log = LoggerFactory.getLogger(LoginHistoryService.class);

    private final LoginHistoryRepository loginHistoryRepository;
    private final MemberRepository memberRepository;

    public LoginHistoryService(LoginHistoryRepository loginHistoryRepository, MemberRepository memberRepository) {
        this.loginHistoryRepository = loginHistoryRepository;
        this.memberRepository = memberRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveLoginHistory(Long memberId, String email, LoginResult result, String ipAddress, String userAgent) {
        try {
            LoginHistory loginHistory = new LoginHistory();
            loginHistory.setMemberId(memberId);
            loginHistory.setEmail(email);
            loginHistory.setResult(result);
            loginHistory.setIpAddress(ipAddress);
            loginHistory.setUserAgent(userAgent);
            loginHistoryRepository.save(loginHistory);
        } catch (Exception exception) {
            log.error("Failed to save login history. memberId={}, email={}, result={}", memberId, email, result, exception);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void lockMember(Long memberId, long lockDurationMinutes) {
        Member member = memberRepository.findById(memberId).orElse(null);
        if (member == null) {
            return;
        }
        member.setStatus(MemberStatus.LOCKED);
        member.setLockedUntil(LocalDateTime.now().plusMinutes(lockDurationMinutes));
    }
}
