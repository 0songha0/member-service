package com.membership.audit.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.membership.IntegrationTestBase;
import com.membership.audit.domain.entity.AuditLog;
import com.membership.audit.domain.repository.AuditLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 감사 이벤트 통합 검증
 */
class AuditEventIntegrationTest extends IntegrationTestBase {

    @Autowired
    private AuditEventListener auditEventListener;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @BeforeEach
    void setUp() {
        auditLogRepository.deleteAll();
    }

    @Test
    void statusChangeEventPersistsAuditLog() {
        auditEventListener.handleStatusChanged(new MemberStatusChangedEvent(
                99L,
                "ADMIN",
                1L,
                "ACTIVE",
                "SUSPENDED",
                "abuse",
                "127.0.0.1"
        ));

        assertThat(auditLogRepository.findAll())
                .hasSize(1)
                .extracting(AuditLog::getAction)
                .containsExactly("STATUS_CHANGED");
    }
}
