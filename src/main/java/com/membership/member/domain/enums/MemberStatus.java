package com.membership.member.domain.enums;

/**
 * 회원 계정 운영 상태
 * 인증 가능 여부와 운영 조치 판단 기준
 */
public enum MemberStatus {
    /** 정상 이용 상태 */
    ACTIVE,
    /** 장기 미사용 상태 */
    DORMANT,
    /** 운영 정지 상태 */
    SUSPENDED,
    /** 로그인 실패 누적 잠금 상태 */
    LOCKED,
    /** 탈퇴 처리 상태 */
    WITHDRAWN
}
