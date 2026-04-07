package com.membership.common.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    AUTH_001(HttpStatus.UNAUTHORIZED, "AUTH_001", "이메일 또는 비밀번호가 올바르지 않습니다"),
    AUTH_002(HttpStatus.UNAUTHORIZED, "AUTH_002", "계정이 잠겨 있습니다"),
    AUTH_003(HttpStatus.UNAUTHORIZED, "AUTH_003", "탈퇴한 계정입니다"),
    AUTH_004(HttpStatus.UNAUTHORIZED, "AUTH_004", "정지된 계정입니다"),
    AUTH_005(HttpStatus.UNAUTHORIZED, "AUTH_005", "Refresh Token이 유효하지 않습니다"),
    AUTH_006(HttpStatus.UNAUTHORIZED, "AUTH_006", "Refresh Token이 만료되었습니다"),
    AUTH_007(HttpStatus.UNAUTHORIZED, "AUTH_007", "재사용된 Refresh Token이 감지되었습니다"),

    MEMBER_001(HttpStatus.CONFLICT, "MEMBER_001", "이미 사용 중인 이메일입니다"),
    MEMBER_002(HttpStatus.CONFLICT, "MEMBER_002", "이미 사용 중인 닉네임입니다"),
    MEMBER_003(HttpStatus.BAD_REQUEST, "MEMBER_003", "새 비밀번호 형식이 올바르지 않습니다"),
    MEMBER_004(HttpStatus.BAD_REQUEST, "MEMBER_004", "현재 비밀번호와 동일한 비밀번호로 변경할 수 없습니다"),
    MEMBER_005(HttpStatus.NOT_FOUND, "MEMBER_005", "회원을 찾을 수 없습니다"),
    MEMBER_006(HttpStatus.CONFLICT, "MEMBER_006", "회원 상태 변경이 불가능합니다"),
    MEMBER_007(HttpStatus.BAD_REQUEST, "MEMBER_007", "탈퇴한 회원의 상태는 변경할 수 없습니다"),
    MEMBER_008(HttpStatus.BAD_REQUEST, "MEMBER_008", "비밀번호가 일치하지 않습니다"),
    MEMBER_009(HttpStatus.BAD_REQUEST, "MEMBER_009", "개인정보가 존재하지 않습니다"),
    MEMBER_010(HttpStatus.CONFLICT, "MEMBER_010", "이미 사용 중인 휴대전화번호입니다"),

    COMMON_001(HttpStatus.BAD_REQUEST, "COMMON_001", "잘못된 요청입니다"),
    COMMON_002(HttpStatus.UNAUTHORIZED, "COMMON_002", "인증이 필요합니다"),
    COMMON_003(HttpStatus.FORBIDDEN, "COMMON_003", "접근 권한이 없습니다"),
    COMMON_004(HttpStatus.TOO_MANY_REQUESTS, "COMMON_004", "요청 횟수를 초과했습니다"),
    COMMON_005(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON_005", "서버 내부 오류가 발생했습니다");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    ErrorCode(HttpStatus httpStatus, String code, String message) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.message = message;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
