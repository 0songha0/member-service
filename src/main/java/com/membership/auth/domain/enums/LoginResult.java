package com.membership.auth.domain.enums;

/**
 * 로그인 시도 결과 분류
 * 외부 응답 단순화와 내부 보안 분석 분리 기준
 */
public enum LoginResult {
    /** 인증 성공 */
    SUCCESS,
    /** 비밀번호 불일치 */
    FAIL_PASSWORD,
    /** 계정 잠금으로 인한 거부 */
    FAIL_LOCKED,
    /** 운영 정지 상태로 인한 거부 */
    FAIL_SUSPENDED,
    /** 탈퇴 계정 인증 시도 */
    FAIL_WITHDRAWN,
    /** 존재하지 않는 이메일 시도 */
    FAIL_NOT_FOUND
}
