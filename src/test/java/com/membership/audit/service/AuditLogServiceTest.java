package com.membership.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.membership.audit.domain.entity.AuditLog;
import com.membership.audit.domain.enums.AuditAction;
import com.membership.audit.domain.repository.AuditLogQueryRepository;
import com.membership.audit.domain.repository.AuditLogRepository;
import com.membership.audit.dto.AuditLogSearchCondition;
import com.membership.common.model.PageResponse;
import com.membership.member.domain.repository.MemberRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 감사 로그 서비스 검증
 */
@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private AuditLogQueryRepository auditLogQueryRepository;

    @Mock
    private MemberRepository memberRepository;

    private AuditLogService auditLogService;

    @BeforeEach
    void setUp() {
        auditLogService = new AuditLogService(
                auditLogRepository,
                auditLogQueryRepository,
                memberRepository,
                new ObjectMapper()
        );
    }

    @Test
    void searchAuditLogsReturnsPagedResponse() {
        AuditLog log = new AuditLog();
        ReflectionTestUtils.setField(log, "id", 1L);
        log.setActorId(99L);
        log.setActorRole("ADMIN");
        log.setTargetMemberId(2L);
        log.setAction(AuditAction.FORCE_LOGOUT.name());
        log.setDetail("{\"reason\":\"security\"}");
        log.setIpAddress("127.0.0.1");
        ReflectionTestUtils.setField(log, "createdAt", LocalDateTime.of(2026, 4, 5, 18, 0));

        when(auditLogQueryRepository.searchAuditLogs(
                new AuditLogSearchCondition(AuditAction.FORCE_LOGOUT, 99L, 2L, "127.0.0.1", null, null),
                PageRequest.of(0, 20)
        )).thenReturn(new PageImpl<>(List.of(log), PageRequest.of(0, 20), 1));

        PageResponse<com.membership.audit.dto.AuditLogResponse> response = auditLogService.searchAuditLogs(
                new AuditLogSearchCondition(AuditAction.FORCE_LOGOUT, 99L, 2L, "127.0.0.1", null, null),
                0,
                20
        );

        assertThat(response.totalElements()).isEqualTo(1L);
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).action()).isEqualTo(AuditAction.FORCE_LOGOUT.name());
    }
}
