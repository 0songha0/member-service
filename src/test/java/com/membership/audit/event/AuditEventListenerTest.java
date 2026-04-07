package com.membership.audit.event;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.refEq;
import static org.mockito.Mockito.verify;

import com.membership.audit.domain.enums.AuditAction;
import com.membership.audit.service.AuditLogService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * 감사 이벤트 리스너 검증
 */
@ExtendWith(MockitoExtension.class)
class AuditEventListenerTest {

    @Mock
    private AuditLogService auditLogService;

    private AuditEventListener listener;

    @BeforeEach
    void setUp() {
        listener = new AuditEventListener(auditLogService);
    }

    // 민감정보 조회 이벤트 감사 로그 저장 검증
    @Test
    void savesSensitiveInfoViewedEvent() {
        listener.handleSensitiveInfoViewed(new MemberSensitiveInfoViewedEvent(
                1L, "ADMIN", 2L, List.of("name", "phone"), "127.0.0.1"
        ));

        verify(auditLogService).save(
                eq(1L),
                eq("ADMIN"),
                eq(2L),
                eq(AuditAction.SENSITIVE_INFO_VIEWED.name()),
                refEq(Map.of("viewedFields", List.of("name", "phone"))),
                eq("127.0.0.1")
        );
    }

    // 토큰 재사용 감지 이벤트 감사 로그 저장 검증
    @Test
    void savesTokenReuseDetectedEvent() {
        listener.handleTokenReuseDetected(new TokenReuseDetectedEvent(
                1L, "USER", 1L, "jti-1", 3, "127.0.0.1"
        ));

        verify(auditLogService).save(
                eq(1L),
                eq("USER"),
                eq(1L),
                eq(AuditAction.TOKEN_REUSE_DETECTED.name()),
                refEq(Map.of("detectedJti", "jti-1", "revokedSessionCount", 3)),
                eq("127.0.0.1")
        );
    }

    // 역할 변경 이벤트 감사 로그 저장 검증
    @Test
    void savesRoleChangedEvent() {
        listener.handleMemberRoleChanged(new MemberRoleChangedEvent(
                1L, "ADMIN", 2L, "USER", "ADMIN", "approved", "127.0.0.1"
        ));

        verify(auditLogService).save(
                eq(1L),
                eq("ADMIN"),
                eq(2L),
                eq(AuditAction.ROLE_CHANGED.name()),
                refEq(Map.of("previousRole", "USER", "newRole", "ADMIN", "reason", "approved")),
                eq("127.0.0.1")
        );
    }

    // 강제 로그아웃 이벤트 감사 로그 저장 검증
    @Test
    void savesForceLogoutEvent() {
        listener.handleMemberForceLogout(new MemberForceLogoutEvent(
                1L, "ADMIN", 2L, 3L, "security", "127.0.0.1"
        ));

        verify(auditLogService).save(
                eq(1L),
                eq("ADMIN"),
                eq(2L),
                eq(AuditAction.FORCE_LOGOUT.name()),
                refEq(Map.of("revokedSessionCount", 3L, "reason", "security")),
                eq("127.0.0.1")
        );
    }

    // 계정 잠금 해제 이벤트 감사 로그 저장 검증
    @Test
    void savesAccountUnlockedEvent() {
        listener.handleAccountUnlocked(new AccountUnlockedEvent(
                1L, "ADMIN", 2L, "verified", "127.0.0.1"
        ));

        verify(auditLogService).save(
                eq(1L),
                eq("ADMIN"),
                eq(2L),
                eq(AuditAction.ACCOUNT_UNLOCKED.name()),
                refEq(Map.of("reason", "verified")),
                eq("127.0.0.1")
        );
    }
}
