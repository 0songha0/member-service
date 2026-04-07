package com.membership.audit.domain.enums;

/**
 * audit_log.action 저장 값
 * 검색 조건과 운영 분석 기준 역할
 */
public enum AuditAction {
    /** 민감정보 원본 조회 */
    SENSITIVE_INFO_VIEWED,
    /** 회원 상태 변경 */
    STATUS_CHANGED,
    /** 비밀번호 변경 */
    PASSWORD_CHANGED,
    /** 회원 탈퇴 완료 */
    MEMBER_WITHDRAWN,
    /** refresh token 재사용 감지 */
    TOKEN_REUSE_DETECTED,
    /** 회원 역할 변경 */
    ROLE_CHANGED,
    /** 강제 로그아웃 */
    FORCE_LOGOUT,
    /** 계정 잠금 해제 */
    ACCOUNT_UNLOCKED
}
