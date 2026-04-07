package com.membership.audit.event;

import com.membership.audit.domain.enums.AuditAction;
import com.membership.audit.service.AuditLogService;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class AuditEventListener {

    private final AuditLogService auditLogService;

    public AuditEventListener(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    // 감사 로그 AFTER_COMMIT 적재 처리
    // REQUIRES_NEW: 읽기 전용 트랜잭션에서도 감사 로그가 저장되도록 별도 트랜잭션 사용
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleSensitiveInfoViewed(MemberSensitiveInfoViewedEvent event) {
        auditLogService.save(
                event.actorId(),
                event.actorRole(),
                event.targetMemberId(),
                AuditAction.SENSITIVE_INFO_VIEWED.name(),
                Map.of("viewedFields", event.viewedFields()),
                event.ipAddress()
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleStatusChanged(MemberStatusChangedEvent event) {
        auditLogService.save(
                event.actorId(),
                event.actorRole(),
                event.targetMemberId(),
                AuditAction.STATUS_CHANGED.name(),
                Map.of(
                        "beforeStatus", event.beforeStatus(),
                        "afterStatus", event.afterStatus(),
                        "reason", event.reason()
                ),
                event.ipAddress()
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handlePasswordChanged(PasswordChangedEvent event) {
        auditLogService.save(
                event.actorId(),
                event.actorRole(),
                event.targetMemberId(),
                AuditAction.PASSWORD_CHANGED.name(),
                Map.of("revokedSessionCount", event.revokedSessionCount()),
                event.ipAddress()
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleMemberWithdrawn(MemberWithdrawnEvent event) {
        auditLogService.save(
                event.actorId(),
                event.actorRole(),
                event.targetMemberId(),
                AuditAction.MEMBER_WITHDRAWN.name(),
                Map.of("withdrawnBy", event.actorRole()),
                event.ipAddress()
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleTokenReuseDetected(TokenReuseDetectedEvent event) {
        auditLogService.save(
                event.actorId(),
                event.actorRole(),
                event.targetMemberId(),
                AuditAction.TOKEN_REUSE_DETECTED.name(),
                Map.of(
                        "detectedJti", event.detectedJti(),
                        "revokedSessionCount", event.revokedSessionCount()
                ),
                event.ipAddress()
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleMemberRoleChanged(MemberRoleChangedEvent event) {
        auditLogService.save(
                event.actorId(),
                event.actorRole(),
                event.targetMemberId(),
                AuditAction.ROLE_CHANGED.name(),
                Map.of(
                        "previousRole", event.previousRole(),
                        "newRole", event.newRole(),
                        "reason", event.reason()
                ),
                event.ipAddress()
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleMemberForceLogout(MemberForceLogoutEvent event) {
        auditLogService.save(
                event.actorId(),
                event.actorRole(),
                event.targetMemberId(),
                AuditAction.FORCE_LOGOUT.name(),
                Map.of(
                        "revokedSessionCount", event.revokedSessionCount(),
                        "reason", event.reason()
                ),
                event.ipAddress()
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleAccountUnlocked(AccountUnlockedEvent event) {
        auditLogService.save(
                event.actorId(),
                event.actorRole(),
                event.targetMemberId(),
                AuditAction.ACCOUNT_UNLOCKED.name(),
                Map.of("reason", event.reason()),
                event.ipAddress()
        );
    }
}
