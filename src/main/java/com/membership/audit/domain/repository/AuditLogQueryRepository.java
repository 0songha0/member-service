package com.membership.audit.domain.repository;

import static com.membership.audit.domain.entity.QAuditLog.auditLog;

import com.membership.audit.domain.entity.AuditLog;
import com.membership.audit.dto.AuditLogSearchCondition;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

@Repository
public class AuditLogQueryRepository {

    private final JPAQueryFactory queryFactory;

    public AuditLogQueryRepository(JPAQueryFactory queryFactory) {
        this.queryFactory = queryFactory;
    }

    public Page<AuditLog> searchByTargetMember(
            Long targetMemberId,
            String action,
            LocalDateTime startDate,
            LocalDateTime endDate,
            Pageable pageable
    ) {
        BooleanBuilder builder = new BooleanBuilder()
                .and(auditLog.targetMemberId.eq(targetMemberId));

        if (StringUtils.hasText(action)) {
            builder.and(auditLog.action.eq(action));
        }
        if (startDate != null) {
            builder.and(auditLog.createdAt.goe(startDate));
        }
        if (endDate != null) {
            builder.and(auditLog.createdAt.loe(endDate));
        }

        List<AuditLog> content = queryFactory
                .selectFrom(auditLog)
                .where(builder)
                .orderBy(auditLog.createdAt.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();

        Long total = queryFactory
                .select(auditLog.count())
                .from(auditLog)
                .where(builder)
                .fetchOne();

        return new PageImpl<>(content, pageable, total != null ? total : 0L);
    }

    public Page<AuditLog> searchAuditLogs(AuditLogSearchCondition condition, Pageable pageable) {
        BooleanBuilder builder = new BooleanBuilder();

        if (condition.action() != null) {
            builder.and(auditLog.action.eq(condition.action().name()));
        }
        if (condition.actorId() != null) {
            builder.and(auditLog.actorId.eq(condition.actorId()));
        }
        if (condition.targetMemberId() != null) {
            builder.and(auditLog.targetMemberId.eq(condition.targetMemberId()));
        }
        if (StringUtils.hasText(condition.ipAddress())) {
            builder.and(auditLog.ipAddress.eq(condition.ipAddress()));
        }
        if (condition.startDate() != null) {
            builder.and(auditLog.createdAt.goe(condition.startDate()));
        }
        if (condition.endDate() != null) {
            builder.and(auditLog.createdAt.loe(condition.endDate()));
        }

        List<AuditLog> content = queryFactory
                .selectFrom(auditLog)
                .where(builder)
                .orderBy(auditLog.createdAt.desc())
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();

        Long total = queryFactory
                .select(auditLog.count())
                .from(auditLog)
                .where(builder)
                .fetchOne();

        return new PageImpl<>(content, pageable, total != null ? total : 0L);
    }
}
