package com.membership.member.domain.enums;

/**
 * 관리자 기능 세분화 기준
 * role 단위 접근 제어를 메서드 단위로 다시 분리하는 용도
 */
public enum Permission {
    /** 회원 목록, 상세 조회 같은 일반 운영 조회 권한 */
    MEMBER_READ,
    /** 회원 정보 수정 계열 운영 권한 */
    MEMBER_WRITE,
    /** 회원 삭제, 탈퇴 처리 계열 권한 */
    MEMBER_DELETE,
    /** 복호화된 개인정보 원본 조회 권한 */
    MEMBER_SENSITIVE_READ,
    /** 회원 상태 변경 권한 */
    MEMBER_STATUS_CHANGE,
    /** USER/ADMIN 역할 승격, 강등 권한 */
    MEMBER_ROLE_CHANGE,
    /** 세션 조회, 강제 로그아웃 계열 권한 */
    MEMBER_SESSION_MANAGE,
    /** 감사 로그 조회 권한 */
    AUDIT_LOG_READ
}
