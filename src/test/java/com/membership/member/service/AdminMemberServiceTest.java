package com.membership.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.membership.audit.event.MemberStatusChangedEvent;
import com.membership.audit.service.AuditLogService;
import com.membership.auth.service.LoginAttemptService;
import com.membership.auth.service.SessionManagementService;
import com.membership.common.exception.BusinessException;
import com.membership.common.exception.ErrorCode;
import com.membership.member.domain.entity.Member;
import com.membership.member.domain.enums.MemberRole;
import com.membership.member.domain.enums.MemberStatus;
import com.membership.member.domain.repository.MemberQueryRepository;
import com.membership.member.domain.repository.MemberRepository;
import com.membership.member.dto.ForceLogoutRequest;
import com.membership.member.dto.ForceLogoutResponse;
import com.membership.member.dto.RoleChangeRequest;
import com.membership.member.dto.RoleChangeResponse;
import com.membership.member.dto.StatusChangeRequest;
import com.membership.member.dto.StatusChangeResponse;
import com.membership.member.dto.UnlockAccountRequest;
import com.membership.member.dto.UnlockAccountResponse;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 관리자 회원 관리 서비스 검증
 */
@ExtendWith(MockitoExtension.class)
class AdminMemberServiceTest {

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private MemberQueryRepository memberQueryRepository;

    @Mock
    private SessionManagementService sessionManagementService;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private MemberCacheService memberCacheService;

    @Mock
    private LoginAttemptService loginAttemptService;

    private AdminMemberService adminMemberService;

    @BeforeEach
    void setUp() {
        adminMemberService = new AdminMemberService(
                memberRepository,
                memberQueryRepository,
                sessionManagementService,
                auditLogService,
                eventPublisher,
                memberCacheService,
                loginAttemptService
        );
    }

    @Test
    void changeStatusSuspendsMemberAndEvictsCache() {
        Member member = new Member();
        ReflectionTestUtils.setField(member, "id", 1L);
        member.setRole(MemberRole.USER);
        member.setStatus(MemberStatus.ACTIVE);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

        StatusChangeResponse response = adminMemberService.changeStatus(
                1L,
                99L,
                new StatusChangeRequest(MemberStatus.SUSPENDED, "abuse"),
                "127.0.0.1"
        );

        assertThat(response.beforeStatus()).isEqualTo("ACTIVE");
        assertThat(response.afterStatus()).isEqualTo("SUSPENDED");
        verify(sessionManagementService).revokeAllSessions(1L);
        verify(memberCacheService).evict(1L);
        verify(eventPublisher).publishEvent(org.mockito.ArgumentMatchers.any(Object.class));
    }

    @Test
    void changeStatusRejectsWithdrawnMember() {
        Member member = new Member();
        ReflectionTestUtils.setField(member, "id", 1L);
        member.setStatus(MemberStatus.WITHDRAWN);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

        assertThatThrownBy(() -> adminMemberService.changeStatus(
                1L,
                99L,
                new StatusChangeRequest(MemberStatus.ACTIVE, "undo"),
                "127.0.0.1"
        ))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MEMBER_007);
    }

    @Test
    void changeRoleUpdatesRoleAndEvictsCache() {
        Member member = new Member();
        ReflectionTestUtils.setField(member, "id", 1L);
        member.setRole(MemberRole.USER);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

        RoleChangeResponse response = adminMemberService.changeRole(
                1L,
                99L,
                new RoleChangeRequest(MemberRole.ADMIN, "approved"),
                "127.0.0.1"
        );

        assertThat(response.previousRole()).isEqualTo(MemberRole.USER);
        assertThat(response.currentRole()).isEqualTo(MemberRole.ADMIN);
        verify(memberCacheService).evict(1L);
        verify(eventPublisher).publishEvent(org.mockito.ArgumentMatchers.any(Object.class));
    }

    @Test
    void changeRoleRejectsSelfChange() {
        Member member = new Member();
        ReflectionTestUtils.setField(member, "id", 1L);
        member.setRole(MemberRole.ADMIN);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

        assertThatThrownBy(() -> adminMemberService.changeRole(
                1L,
                1L,
                new RoleChangeRequest(MemberRole.USER, "self"),
                "127.0.0.1"
        ))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.COMMON_003);
    }

    @Test
    void forceLogoutRevokesSessions() {
        Member member = new Member();
        ReflectionTestUtils.setField(member, "id", 1L);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(sessionManagementService.revokeAllSessions(1L)).thenReturn(3L);

        ForceLogoutResponse response = adminMemberService.forceLogout(
                1L,
                99L,
                new ForceLogoutRequest("security"),
                "127.0.0.1"
        );

        assertThat(response.revokedSessionCount()).isEqualTo(3L);
        verify(sessionManagementService).revokeAllSessions(1L);
        verify(eventPublisher).publishEvent(org.mockito.ArgumentMatchers.any(Object.class));
    }

    @Test
    void unlockAccountResetsLoginAttempts() {
        Member member = new Member();
        ReflectionTestUtils.setField(member, "id", 1L);
        member.setEmail("user@example.com");
        member.setStatus(MemberStatus.LOCKED);
        member.setLockedUntil(java.time.LocalDateTime.now().plusMinutes(30));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

        UnlockAccountResponse response = adminMemberService.unlockAccount(
                1L,
                99L,
                new UnlockAccountRequest("verified"),
                "127.0.0.1"
        );

        assertThat(response.status()).isEqualTo("ACTIVE");
        verify(loginAttemptService).resetFailCount("user@example.com");
        verify(memberCacheService).evict(1L);
        verify(eventPublisher).publishEvent(org.mockito.ArgumentMatchers.any(Object.class));
    }

    @Test
    void unlockAccountRejectsNonLockedMember() {
        Member member = new Member();
        ReflectionTestUtils.setField(member, "id", 1L);
        member.setStatus(MemberStatus.ACTIVE);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

        assertThatThrownBy(() -> adminMemberService.unlockAccount(
                1L,
                99L,
                new UnlockAccountRequest("verified"),
                "127.0.0.1"
        ))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MEMBER_006);
    }
}
