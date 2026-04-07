package com.membership.audit.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.membership.audit.domain.entity.AuditLog;
import com.membership.audit.domain.repository.AuditLogQueryRepository;
import com.membership.audit.domain.repository.AuditLogRepository;
import com.membership.audit.dto.AuditLogSearchCondition;
import com.membership.audit.dto.AuditLogResponse;
import com.membership.common.exception.BusinessException;
import com.membership.common.exception.ErrorCode;
import com.membership.common.model.PageResponse;
import com.membership.member.domain.repository.MemberRepository;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    private final AuditLogRepository auditLogRepository;
    private final AuditLogQueryRepository auditLogQueryRepository;
    private final MemberRepository memberRepository;
    private final ObjectMapper objectMapper;

    public AuditLogService(
            AuditLogRepository auditLogRepository,
            AuditLogQueryRepository auditLogQueryRepository,
            MemberRepository memberRepository,
            ObjectMapper objectMapper
    ) {
        this.auditLogRepository = auditLogRepository;
        this.auditLogQueryRepository = auditLogQueryRepository;
        this.memberRepository = memberRepository;
        this.objectMapper = objectMapper;
    }

    public void save(Long actorId, String actorRole, Long targetMemberId, String action, Object detail, String ipAddress) {
        AuditLog auditLog = new AuditLog();
        auditLog.setActorId(actorId);
        auditLog.setActorRole(actorRole);
        auditLog.setTargetMemberId(targetMemberId);
        auditLog.setAction(action);
        auditLog.setDetail(toJson(detail));
        auditLog.setIpAddress(ipAddress);
        auditLogRepository.save(auditLog);
        log.info("Audit log saved. action={}, actorId={}, targetMemberId={}", action, actorId, targetMemberId);
    }

    public PageResponse<AuditLogResponse> getAuditLogs(
            Long memberId,
            String action,
            LocalDateTime startDate,
            LocalDateTime endDate,
            int page,
            int size
    ) {
        if (!memberRepository.existsById(memberId)) {
            throw new BusinessException(ErrorCode.MEMBER_005);
        }

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Page<AuditLogResponse> resultPage = auditLogQueryRepository
                .searchByTargetMember(memberId, action, startDate, endDate, pageable)
                .map(this::toResponse);

        return PageResponse.from(resultPage);
    }

    public PageResponse<AuditLogResponse> searchAuditLogs(AuditLogSearchCondition condition, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Page<AuditLogResponse> resultPage = auditLogQueryRepository.searchAuditLogs(condition, pageable)
                .map(this::toResponse);
        return PageResponse.from(resultPage);
    }

    private AuditLogResponse toResponse(AuditLog auditLog) {
        return new AuditLogResponse(
                auditLog.getId(),
                auditLog.getActorId(),
                auditLog.getActorRole(),
                auditLog.getAction(),
                fromJson(auditLog.getDetail()),
                auditLog.getIpAddress(),
                auditLog.getCreatedAt()
        );
    }

    private String toJson(Object detail) {
        try {
            return detail == null ? null : objectMapper.writeValueAsString(detail);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize audit log detail", exception);
        }
    }

    private Object fromJson(String detail) {
        if (detail == null || detail.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(detail, Map.class);
        } catch (JsonProcessingException exception) {
            log.warn("Failed to deserialize audit log detail: {}", detail, exception);
            return detail;
        }
    }
}
