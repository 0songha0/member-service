package com.membership.member.domain.repository;

import static com.membership.member.domain.entity.QMember.member;
import static com.membership.member.domain.entity.QMemberPrivacy.memberPrivacy;

import com.membership.member.domain.entity.Member;
import com.membership.member.dto.MemberSearchCondition;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.Order;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.dsl.ComparableExpressionBase;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

@Repository
/**
 * 관리자 회원 검색 QueryDSL 처리 담당
 * 단순 CRUD와 분리된 동적 검색 전용
 */
public class MemberQueryRepository {

    private final JPAQueryFactory queryFactory;

    public MemberQueryRepository(JPAQueryFactory queryFactory) {
        this.queryFactory = queryFactory;
    }

    /** 관리자 목록 검색 처리용 */
    public Page<Member> searchMembers(MemberSearchCondition condition, Pageable pageable) {
        BooleanBuilder builder = new BooleanBuilder();

        if (condition.status() != null) {
            builder.and(member.status.eq(condition.status()));
        }
        if (condition.role() != null) {
            builder.and(member.role.eq(condition.role()));
        }
        if (StringUtils.hasText(condition.email())) {
            builder.and(member.email.containsIgnoreCase(condition.email()));
        }
        if (StringUtils.hasText(condition.nickname())) {
            builder.and(member.nickname.containsIgnoreCase(condition.nickname()));
        }
        if (condition.startDate() != null) {
            builder.and(member.createdAt.goe(condition.startDate().atStartOfDay()));
        }
        if (condition.endDate() != null) {
            builder.and(member.createdAt.lt(condition.endDate().plusDays(1).atStartOfDay()));
        }

        List<Member> content = queryFactory
                .selectFrom(member)
                .leftJoin(member.privacy, memberPrivacy).fetchJoin()
                .where(builder)
                .orderBy(getOrderSpecifier(pageable))
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();

        Long total = queryFactory
                .select(member.count())
                .from(member)
                .where(builder)
                .fetchOne();

        return new PageImpl<>(content, pageable, total != null ? total : 0L);
    }

    /** 허용된 목록 정렬 컬럼 선택용 */
    private OrderSpecifier<?> getOrderSpecifier(Pageable pageable) {
        if (pageable.getSort().isUnsorted()) {
            return member.createdAt.desc();
        }
        Sort.Order order = pageable.getSort().iterator().next();
        ComparableExpressionBase<?> expression = switch (order.getProperty()) {
            case "lastLoginAt" -> member.lastLoginAt;
            case "nickname" -> member.nickname;
            default -> member.createdAt;
        };
        return new OrderSpecifier<>(order.isAscending() ? Order.ASC : Order.DESC, expression);
    }
}
