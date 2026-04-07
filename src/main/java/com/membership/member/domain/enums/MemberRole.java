package com.membership.member.domain.enums;

import java.util.Set;

/**
 * 서비스 기본 역할 정의
 * 실제 접근 제어는 permission 기준으로 추가 분리
 */
public enum MemberRole {
    /** 일반 회원 전용 역할 */
    USER(Set.of()),
    /** 운영용 관리자 역할 */
    ADMIN(Set.of(
            Permission.MEMBER_READ,
            Permission.MEMBER_WRITE,
            Permission.MEMBER_DELETE,
            Permission.MEMBER_SENSITIVE_READ,
            Permission.MEMBER_STATUS_CHANGE,
            Permission.MEMBER_ROLE_CHANGE,
            Permission.MEMBER_SESSION_MANAGE,
            Permission.AUDIT_LOG_READ
    ));

    private final Set<Permission> permissions;

    MemberRole(Set<Permission> permissions) {
        this.permissions = permissions;
    }

    /** role을 authority 집합으로 펼칠 때 사용 */
    public Set<Permission> getPermissions() {
        return permissions;
    }

    /** 권한 포함 여부 확인용 */
    public boolean hasPermission(Permission permission) {
        return permissions.contains(permission);
    }
}
