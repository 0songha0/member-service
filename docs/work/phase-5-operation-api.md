# Phase 5: 운영 관리 API

> 관리자가 실제 운영에서 필요한 회원 관리 API를 구현합니다.

## 목차

1. [현재 구조 분석](#1-현재-구조-분석)
2. [추가할 운영 API](#2-추가할-운영-api)
3. [구현 가이드](#3-구현-가이드)
4. [테스트](#4-테스트)

---

## 1. 초기 구조 분석

### 1.1 패키지 구조

```
com.membership/
├── auth/
│   ├── controller/AuthController.java
│   ├── service/
│   │   ├── AuthService.java
│   │   ├── SessionManagementService.java      # revokeAllSessions() 존재
│   │   └── LoginAttemptService.java
│   └── domain/enums/LoginResult.java
│
├── member/
│   ├── controller/
│   │   ├── MemberController.java
│   │   └── AdminMemberController.java         # 여기에 운영 API 추가
│   ├── service/
│   │   ├── MemberService.java
│   │   └── AdminMemberService.java            # 여기에 운영 로직 추가
│   └── domain/enums/
│       ├── MemberRole.java                    # USER, ADMIN
│       ├── Permission.java                    # 권한 enum
│       └── MemberStatus.java                  # ACTIVE, SUSPENDED, LOCKED, etc.
│
└── audit/
    ├── service/AuditLogService.java
    ├── event/
    │   ├── MemberStatusChangedEvent.java
    │   ├── MemberSensitiveInfoViewedEvent.java
    │   └── AuditEventListener.java
    └── domain/
        ├── entity/AuditLog.java
        ├── enums/AuditAction.java             # 감사 로그 액션
        └── repository/
            ├── AuditLogRepository.java
            └── AuditLogQueryRepository.java   # QueryDSL 검색
```

### 1.2 초기 기준 기능

**Permission enum** (`member/domain/enums/Permission.java`):
```java
public enum Permission {
    MEMBER_READ,
    MEMBER_WRITE,
    MEMBER_DELETE,
    MEMBER_SENSITIVE_READ,
    MEMBER_STATUS_CHANGE,
    MEMBER_ROLE_CHANGE,
    MEMBER_SESSION_MANAGE,
    AUDIT_LOG_READ
}
```

**AuditAction enum** (`audit/domain/enums/AuditAction.java`):
```java
public enum AuditAction {
    SENSITIVE_INFO_VIEWED,
    STATUS_CHANGED,
    PASSWORD_CHANGED,
    MEMBER_WITHDRAWN,
    TOKEN_REUSE_DETECTED,
    ROLE_CHANGED,
    FORCE_LOGOUT,
    ACCOUNT_UNLOCKED
}
```

**AdminMemberController 기준 엔드포인트**:
- `GET /api/v1/admin/members` - 회원 목록 조회
- `GET /api/v1/admin/members/{memberId}` - 회원 상세 조회
- `GET /api/v1/admin/members/{memberId}/sensitive` - 민감정보 조회
- `PATCH /api/v1/admin/members/{memberId}/status` - 상태 변경 (ACTIVE ↔ SUSPENDED)
- `GET /api/v1/admin/members/{memberId}/audit-logs` - 감사 로그 조회

**SessionManagementService 현재 메서드**:
```java
public long revokeAllSessions(Long userId) {
    // 특정 사용자의 모든 Refresh Token 삭제
}
```

---

## 2. 추가할 운영 API

### 2.1 우선순위 상 (필수)

#### 1. 역할 변경 API
```
PATCH /api/v1/admin/members/{memberId}/role
권한: MEMBER_ROLE_CHANGE
목적: 기존 USER를 ADMIN으로 승격/강등
```

#### 2. 강제 로그아웃 API
```
POST /api/v1/admin/members/{memberId}/force-logout
권한: MEMBER_SESSION_MANAGE
목적: 보안 이슈 발생 시 특정 회원의 모든 세션 즉시 종료
```

#### 3. 잠금 해제 API
```
POST /api/v1/admin/members/{memberId}/unlock
권한: MEMBER_STATUS_CHANGE (기존)
목적: 로그인 5회 실패로 LOCKED된 계정 수동 해제
```

#### 4. 감사 로그 검색 확장
```
GET /api/v1/admin/audit-logs
권한: AUDIT_LOG_READ (기존)
기능: action, actorId, targetMemberId, ipAddress, 기간 필터 추가
```

### 2.2 우선순위 중 (선택)

#### 5. 세션 조회 API
```
GET /api/v1/admin/members/{memberId}/sessions
권한: MEMBER_SESSION_MANAGE
목적: 특정 회원의 활성 세션 목록 조회
```

---

## 3. 구현 가이드

### Step 1: 역할 변경 API

#### 1.1 Permission enum 수정

**파일**: `member/domain/enums/Permission.java`

```java
public enum Permission {
    MEMBER_READ,
    MEMBER_WRITE,
    MEMBER_DELETE,
    MEMBER_SENSITIVE_READ,
    MEMBER_STATUS_CHANGE,
    MEMBER_ROLE_CHANGE,        // 역할 변경
    MEMBER_SESSION_MANAGE,     // 세션 조회 및 강제 로그아웃
    AUDIT_LOG_READ
}
```

#### 1.2 MemberRole enum 수정

**파일**: `member/domain/enums/MemberRole.java`

```java
public enum MemberRole {
    USER(Set.of()),
    ADMIN(Set.of(
            Permission.MEMBER_READ,
            Permission.MEMBER_WRITE,
            Permission.MEMBER_DELETE,
            Permission.MEMBER_SENSITIVE_READ,
            Permission.MEMBER_STATUS_CHANGE,
            Permission.MEMBER_ROLE_CHANGE,        // 추가
            Permission.MEMBER_SESSION_MANAGE,     // 추가
            Permission.AUDIT_LOG_READ
    ));

    // ... 나머지 동일
}
```

#### 1.3 AuditAction enum 수정

**파일**: `audit/domain/enums/AuditAction.java`

```java
public enum AuditAction {
    SENSITIVE_INFO_VIEWED,
    STATUS_CHANGED,
    PASSWORD_CHANGED,
    MEMBER_WITHDRAWN,
    TOKEN_REUSE_DETECTED,
    ROLE_CHANGED,
    FORCE_LOGOUT,
    ACCOUNT_UNLOCKED
}
```

#### 1.4 DTO 생성

**파일**: `member/dto/RoleChangeRequest.java`

```java
package com.membership.member.dto;

import com.membership.member.domain.enums.MemberRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RoleChangeRequest(
        @Schema(example = "ADMIN", description = "변경할 역할")
        @NotNull MemberRole role,

        @Schema(example = "CS팀 승인 완료", description = "변경 사유")
        @NotBlank String reason
) {
}
```

**파일**: `member/dto/RoleChangeResponse.java`

```java
package com.membership.member.dto;

import com.membership.member.domain.enums.MemberRole;
import io.swagger.v3.oas.annotations.media.Schema;

public record RoleChangeResponse(
        @Schema(example = "1")
        Long memberId,

        @Schema(example = "ADMIN")
        MemberRole previousRole,

        @Schema(example = "ADMIN")
        MemberRole currentRole,

        @Schema(example = "CS팀 승인 완료")
        String reason
) {
}
```

#### 1.5 Event 생성

**파일**: `audit/event/MemberRoleChangedEvent.java`

```java
package com.membership.audit.event;

import com.membership.member.domain.enums.MemberRole;

public record MemberRoleChangedEvent(
        Long memberId,
        Long actorId,
        MemberRole previousRole,
        MemberRole newRole,
        String reason,
        String ipAddress
) {
}
```

#### 1.6 AdminMemberService 메서드 추가

**파일**: `member/service/AdminMemberService.java`

```java
@Transactional
public RoleChangeResponse changeRole(Long memberId, Long actorId, RoleChangeRequest request, String ipAddress) {
    // 1. 대상 회원 조회
    Member member = memberRepository.findById(memberId)
            .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_001));

    // 2. 자기 자신의 역할 변경 방지
    if (memberId.equals(actorId)) {
        throw new BusinessException(ErrorCode.COMMON_004); // 권한 없음
    }

    // 3. 이전 역할 저장
    MemberRole previousRole = member.getRole();

    // 4. 역할 변경
    member.changeRole(request.role());

    // 5. 이벤트 발행 (감사 로그 기록용)
    applicationEventPublisher.publishEvent(new MemberRoleChangedEvent(
            memberId,
            actorId,
            previousRole,
            request.role(),
            request.reason(),
            ipAddress
    ));

    // 6. 응답 생성
    return new RoleChangeResponse(
            memberId,
            previousRole,
            request.role(),
            request.reason()
    );
}
```

**Member Entity에 메서드 추가**:

**파일**: `member/domain/entity/Member.java`

```java
public void changeRole(MemberRole newRole) {
    this.role = newRole;
}
```

#### 1.7 Controller 엔드포인트 추가

**파일**: `member/controller/AdminMemberController.java`

```java
@Operation(
        summary = "회원 역할 변경",
        description = "기존 USER를 ADMIN으로 승격하거나 ADMIN을 USER로 강등합니다. 감사 로그가 기록됩니다. 필요 권한: MEMBER_ROLE_CHANGE",
        security = @SecurityRequirement(name = "bearerAuth")
)
@ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "역할 변경 성공"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "400",
                description = "자기 자신의 역할 변경 시도",
                content = @Content(
                        mediaType = "application/json",
                        examples = @ExampleObject(value = """
                                {
                                    "success": false,
                                    "message": "권한이 없습니다.",
                                    "data": null
                                }
                                """)
                )
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "401",
                description = "인증되지 않은 사용자"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "403",
                description = "권한 없음 (MEMBER_ROLE_CHANGE 필요)"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "404",
                description = "회원을 찾을 수 없음"
        )
})
@PatchMapping("/{memberId}/role")
@PreAuthorize("hasAuthority('MEMBER_ROLE_CHANGE')")
@RateLimit(type = "general")
public ResponseEntity<ApiResponse<RoleChangeResponse>> changeRole(
        @PathVariable Long memberId,
        @AuthenticationPrincipal Long actorId,
        @Valid @RequestBody RoleChangeRequest request,
        HttpServletRequest httpServletRequest
) {
    return ResponseEntity.ok(ApiResponse.success(
            adminMemberService.changeRole(memberId, actorId, request, IpUtils.getClientIp(httpServletRequest))
    ));
}
```

#### 1.8 Event Listener 수정

**파일**: `audit/event/AuditEventListener.java`

기존 리스너에 새 이벤트 핸들러 추가:

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
public void handleMemberRoleChanged(MemberRoleChangedEvent event) {
    String details = String.format(
            "{\"previousRole\":\"%s\",\"newRole\":\"%s\",\"reason\":\"%s\"}",
            event.previousRole(),
            event.newRole(),
            event.reason()
    );

    AuditLog auditLog = AuditLog.builder()
            .memberId(event.memberId())
            .actorId(event.actorId())
            .action(AuditAction.ROLE_CHANGED)
            .details(details)
            .ipAddress(event.ipAddress())
            .build();

    auditLogRepository.save(auditLog);
}
```

---

### Step 2: 강제 로그아웃 API

#### 2.1 DTO 생성

**파일**: `member/dto/ForceLogoutRequest.java`

```java
package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record ForceLogoutRequest(
        @Schema(example = "보안 이슈로 인한 강제 로그아웃", description = "강제 로그아웃 사유")
        @NotBlank String reason
) {
}
```

**파일**: `member/dto/ForceLogoutResponse.java`

```java
package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record ForceLogoutResponse(
        @Schema(example = "1")
        Long memberId,

        @Schema(example = "3")
        long revokedSessionCount,

        @Schema(example = "보안 이슈로 인한 강제 로그아웃")
        String reason
) {
}
```

#### 2.2 Event 생성

**파일**: `audit/event/MemberForceLogoutEvent.java`

```java
package com.membership.audit.event;

public record MemberForceLogoutEvent(
        Long memberId,
        Long actorId,
        long revokedSessionCount,
        String reason,
        String ipAddress
) {
}
```

#### 2.3 AdminMemberService 메서드 추가

```java
@Transactional
public ForceLogoutResponse forceLogout(Long memberId, Long actorId, ForceLogoutRequest request, String ipAddress) {
    // 1. 대상 회원 조회
    Member member = memberRepository.findById(memberId)
            .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_001));

    // 2. 모든 세션 폐기 (SessionManagementService 사용)
    long revokedCount = sessionManagementService.revokeAllSessions(memberId);

    // 3. 이벤트 발행 (감사 로그 기록용)
    applicationEventPublisher.publishEvent(new MemberForceLogoutEvent(
            memberId,
            actorId,
            revokedCount,
            request.reason(),
            ipAddress
    ));

    // 4. 응답 생성
    return new ForceLogoutResponse(
            memberId,
            revokedCount,
            request.reason()
    );
}
```

#### 2.4 Controller 엔드포인트 추가

```java
@Operation(
        summary = "강제 로그아웃",
        description = "특정 회원의 모든 세션을 즉시 종료합니다. 보안 이슈 발생 시 사용합니다. 감사 로그가 기록됩니다. 필요 권한: MEMBER_SESSION_MANAGE",
        security = @SecurityRequirement(name = "bearerAuth")
)
@ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "강제 로그아웃 성공"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "401",
                description = "인증되지 않은 사용자"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "403",
                description = "권한 없음 (MEMBER_SESSION_MANAGE 필요)"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "404",
                description = "회원을 찾을 수 없음"
        )
})
@PostMapping("/{memberId}/force-logout")
@PreAuthorize("hasAuthority('MEMBER_SESSION_MANAGE')")
@RateLimit(type = "general")
public ResponseEntity<ApiResponse<ForceLogoutResponse>> forceLogout(
        @PathVariable Long memberId,
        @AuthenticationPrincipal Long actorId,
        @Valid @RequestBody ForceLogoutRequest request,
        HttpServletRequest httpServletRequest
) {
    return ResponseEntity.ok(ApiResponse.success(
            adminMemberService.forceLogout(memberId, actorId, request, IpUtils.getClientIp(httpServletRequest))
    ));
}
```

#### 2.5 Event Listener 추가

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
public void handleMemberForceLogout(MemberForceLogoutEvent event) {
    String details = String.format(
            "{\"revokedSessionCount\":%d,\"reason\":\"%s\"}",
            event.revokedSessionCount(),
            event.reason()
    );

    AuditLog auditLog = AuditLog.builder()
            .memberId(event.memberId())
            .actorId(event.actorId())
            .action(AuditAction.FORCE_LOGOUT)
            .details(details)
            .ipAddress(event.ipAddress())
            .build();

    auditLogRepository.save(auditLog);
}
```

---

### Step 3: 잠금 해제 API

#### 3.1 DTO 생성

**파일**: `member/dto/UnlockAccountRequest.java`

```java
package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record UnlockAccountRequest(
        @Schema(example = "본인 확인 완료", description = "잠금 해제 사유")
        @NotBlank String reason
) {
}
```

**파일**: `member/dto/UnlockAccountResponse.java`

```java
package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record UnlockAccountResponse(
        @Schema(example = "1")
        Long memberId,

        @Schema(example = "ACTIVE")
        String status,

        @Schema(example = "본인 확인 완료")
        String reason
) {
}
```

#### 3.2 Event 생성

**파일**: `audit/event/AccountUnlockedEvent.java`

```java
package com.membership.audit.event;

public record AccountUnlockedEvent(
        Long memberId,
        Long actorId,
        String reason,
        String ipAddress
) {
}
```

#### 3.3 AdminMemberService 메서드 추가

```java
@Transactional
public UnlockAccountResponse unlockAccount(Long memberId, Long actorId, UnlockAccountRequest request, String ipAddress) {
    // 1. 대상 회원 조회
    Member member = memberRepository.findById(memberId)
            .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_001));

    // 2. LOCKED 상태가 아니면 오류
    if (member.getStatus() != MemberStatus.LOCKED) {
        throw new BusinessException(ErrorCode.MEMBER_005); // 상태 변경 불가
    }

    // 3. 상태 변경: LOCKED → ACTIVE
    member.unlock();

    // 4. Redis 로그인 실패 카운트 초기화
    loginAttemptService.resetAttempts(member.getEmail());

    // 5. 이벤트 발행 (감사 로그 기록용)
    applicationEventPublisher.publishEvent(new AccountUnlockedEvent(
            memberId,
            actorId,
            request.reason(),
            ipAddress
    ));

    // 6. 응답 생성
    return new UnlockAccountResponse(
            memberId,
            member.getStatus().name(),
            request.reason()
    );
}
```

**Member Entity에 메서드 추가**:

```java
public void unlock() {
    if (this.status != MemberStatus.LOCKED) {
        throw new IllegalStateException("Only LOCKED members can be unlocked");
    }
    this.status = MemberStatus.ACTIVE;
    this.lockedUntil = null;
}
```

#### 3.4 Controller 엔드포인트 추가

```java
@Operation(
        summary = "계정 잠금 해제",
        description = "로그인 5회 실패로 LOCKED된 계정을 수동으로 해제합니다. 감사 로그가 기록됩니다. 필요 권한: MEMBER_STATUS_CHANGE",
        security = @SecurityRequirement(name = "bearerAuth")
)
@ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "잠금 해제 성공"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "400",
                description = "LOCKED 상태가 아닌 계정",
                content = @Content(
                        mediaType = "application/json",
                        examples = @ExampleObject(value = """
                                {
                                    "success": false,
                                    "message": "회원 상태를 변경할 수 없습니다.",
                                    "data": null
                                }
                                """)
                )
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "401",
                description = "인증되지 않은 사용자"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "403",
                description = "권한 없음 (MEMBER_STATUS_CHANGE 필요)"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "404",
                description = "회원을 찾을 수 없음"
        )
})
@PostMapping("/{memberId}/unlock")
@PreAuthorize("hasAuthority('MEMBER_STATUS_CHANGE')")
@RateLimit(type = "general")
public ResponseEntity<ApiResponse<UnlockAccountResponse>> unlockAccount(
        @PathVariable Long memberId,
        @AuthenticationPrincipal Long actorId,
        @Valid @RequestBody UnlockAccountRequest request,
        HttpServletRequest httpServletRequest
) {
    return ResponseEntity.ok(ApiResponse.success(
            adminMemberService.unlockAccount(memberId, actorId, request, IpUtils.getClientIp(httpServletRequest))
    ));
}
```

#### 3.5 Event Listener 추가

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
public void handleAccountUnlocked(AccountUnlockedEvent event) {
    String details = String.format(
            "{\"reason\":\"%s\"}",
            event.reason()
    );

    AuditLog auditLog = AuditLog.builder()
            .memberId(event.memberId())
            .actorId(event.actorId())
            .action(AuditAction.ACCOUNT_UNLOCKED)
            .details(details)
            .ipAddress(event.ipAddress())
            .build();

    auditLogRepository.save(auditLog);
}
```

---

### Step 4: 감사 로그 검색 확장

#### 4.1 감사 로그 검색 조건 DTO 생성

**파일**: `audit/dto/AuditLogSearchCondition.java`

```java
package com.membership.audit.dto;

import com.membership.audit.domain.enums.AuditAction;
import java.time.LocalDateTime;

public record AuditLogSearchCondition(
        AuditAction action,
        Long actorId,
        Long memberId,  // targetMemberId
        String ipAddress,
        LocalDateTime startDate,
        LocalDateTime endDate
) {
}
```

#### 4.2 AuditLogQueryRepository 수정

**파일**: `audit/domain/repository/AuditLogQueryRepository.java`

기존에 QueryDSL이 있다면 동적 쿼리 추가:

```java
public Page<AuditLog> searchAuditLogs(AuditLogSearchCondition condition, Pageable pageable) {
    QAuditLog auditLog = QAuditLog.auditLog;

    BooleanBuilder builder = new BooleanBuilder();

    // action 필터
    if (condition.action() != null) {
        builder.and(auditLog.action.eq(condition.action()));
    }

    // actorId 필터
    if (condition.actorId() != null) {
        builder.and(auditLog.actorId.eq(condition.actorId()));
    }

    // memberId 필터 (대상 회원)
    if (condition.memberId() != null) {
        builder.and(auditLog.memberId.eq(condition.memberId()));
    }

    // ipAddress 필터
    if (condition.ipAddress() != null && !condition.ipAddress().isBlank()) {
        builder.and(auditLog.ipAddress.eq(condition.ipAddress()));
    }

    // 기간 필터
    if (condition.startDate() != null) {
        builder.and(auditLog.createdAt.goe(condition.startDate()));
    }
    if (condition.endDate() != null) {
        builder.and(auditLog.createdAt.loe(condition.endDate()));
    }

    // 쿼리 실행
    List<AuditLog> results = queryFactory
            .selectFrom(auditLog)
            .where(builder)
            .orderBy(auditLog.createdAt.desc())
            .offset(pageable.getOffset())
            .limit(pageable.getPageSize())
            .fetch();

    long total = queryFactory
            .selectFrom(auditLog)
            .where(builder)
            .fetchCount();

    return new PageImpl<>(results, pageable, total);
}
```

#### 4.3 AuditLogService 메서드 추가

**파일**: `audit/service/AuditLogService.java`

```java
public PageResponse<AuditLogResponse> searchAuditLogs(AuditLogSearchCondition condition, int page, int size) {
    Pageable pageable = PageRequest.of(page, size);
    Page<AuditLog> auditLogPage = auditLogQueryRepository.searchAuditLogs(condition, pageable);

    List<AuditLogResponse> content = auditLogPage.getContent().stream()
            .map(log -> new AuditLogResponse(
                    log.getId(),
                    log.getMemberId(),
                    log.getActorId(),
                    log.getAction().name(),
                    log.getDetails(),
                    log.getIpAddress(),
                    log.getCreatedAt()
            ))
            .toList();

    return new PageResponse<>(
            content,
            auditLogPage.getNumber(),
            auditLogPage.getSize(),
            auditLogPage.getTotalElements(),
            auditLogPage.getTotalPages()
    );
}
```

#### 4.4 Controller 엔드포인트 추가

**AdminAuditController.java 새로 생성** 또는 **AdminMemberController에 추가**:

```java
@Operation(
        summary = "감사 로그 검색",
        description = "다양한 조건으로 감사 로그를 검색합니다. 필요 권한: AUDIT_LOG_READ",
        security = @SecurityRequirement(name = "bearerAuth")
)
@ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "감사 로그 조회 성공"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "401",
                description = "인증되지 않은 사용자"
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "403",
                description = "권한 없음 (AUDIT_LOG_READ 필요)"
        )
})
@GetMapping("/audit-logs")
@PreAuthorize("hasAuthority('AUDIT_LOG_READ')")
@RateLimit(type = "general")
public ResponseEntity<ApiResponse<PageResponse<AuditLogResponse>>> searchAuditLogs(
        @RequestParam(required = false) AuditAction action,
        @RequestParam(required = false) Long actorId,
        @RequestParam(required = false) Long memberId,
        @RequestParam(required = false) String ipAddress,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
) {
    AuditLogSearchCondition condition = new AuditLogSearchCondition(
            action, actorId, memberId, ipAddress, startDate, endDate
    );

    return ResponseEntity.ok(ApiResponse.success(
            auditLogService.searchAuditLogs(condition, page, size)
    ));
}
```

---

### Step 5: 활성 세션 조회 API

#### 5.1 SessionManagementService 메서드 추가

**파일**: `auth/service/SessionManagementService.java`

```java
public Set<String> getUserSessions(Long userId) {
    Set<String> sessionIds = stringRedisTemplate.opsForSet().members(userSessionsKey(userId));
    return sessionIds != null ? sessionIds : Set.of();
}

public RefreshTokenMetadata getSessionMetadata(String jti) {
    String metadataJson = stringRedisTemplate.opsForValue().get(refreshKey(jti));
    if (metadataJson == null) {
        return null;
    }
    return deserializeMetadata(metadataJson);
}
```

#### 5.2 DTO 생성

**파일**: `member/dto/SessionResponse.java`

```java
package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record SessionResponse(
        @Schema(example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890")
        String jti,

        @Schema(example = "2024-06-22T10:30:00Z")
        String expiresAt
) {
}
```

**파일**: `member/dto/SessionListResponse.java`

```java
package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record SessionListResponse(
        @Schema(example = "1")
        Long memberId,

        @Schema(example = "3")
        int sessionCount,

        List<SessionResponse> sessions
) {
}
```

#### 5.3 AdminMemberService 메서드 추가

```java
public SessionListResponse getUserSessions(Long memberId) {
    Member member = getMember(memberId);

    Set<String> sessionJtis = sessionManagementService.getUserSessions(memberId);

    List<SessionResponse> sessions = sessionJtis.stream()
            .map(jti -> {
                SessionManagementService.RefreshTokenMetadata metadata =
                        sessionManagementService.getSessionMetadata(jti);
                if (metadata == null) {
                    sessionManagementService.removeSessionReference(jti, memberId);
                    return null;
                }
                return new SessionResponse(jti, metadata.expiresAt());
            })
            .filter(session -> session != null)
            .toList();

    return new SessionListResponse(
            memberId,
            sessions.size(),
            sessions
    );
}
```

#### 5.4 Controller 엔드포인트 추가

```java
@Operation(
        summary = "회원 활성 세션 조회",
        description = "특정 회원의 활성 세션 목록을 조회합니다. 필요 권한: MEMBER_SESSION_MANAGE",
        security = @SecurityRequirement(name = "bearerAuth")
)
@GetMapping("/{memberId}/sessions")
@PreAuthorize("hasAuthority('MEMBER_SESSION_MANAGE')")
@RateLimit(type = "general")
public ResponseEntity<ApiResponse<SessionListResponse>> getUserSessions(
        @PathVariable Long memberId
) {
    return ResponseEntity.ok(ApiResponse.success(
            adminMemberService.getUserSessions(memberId)
    ));
}
```

---

### Step 6: 탈퇴 회원 개인정보 파기 API

#### 6.1 개요

**목적**: 개인정보보호법 제21조에 따라 탈퇴 후 일정 기간(30일) 경과한 회원의 개인정보를 파기합니다.

**정책**:
- 탈퇴 후 30일 보존 (법적 보호 기간)
- 30일 경과 시 개인정보 완전 삭제
- member_privacy 테이블 삭제
- member 테이블 정보 익명화

**실행 방식**:
- 관리자가 수동 실행 (API 호출)
- 향후 @Scheduled로 자동화 가능

#### 6.2 Repository 메서드 추가

**파일**: `member/repository/MemberRepository.java`

```java
/**
 * 탈퇴 후 일정 기간 경과한 회원 조회
 * @param status WITHDRAWN
 * @param withdrawnBefore 기준 시각 (예: 30일 전)
 */
List<Member> findByStatusAndWithdrawnAtBefore(
    MemberStatus status,
    LocalDateTime withdrawnBefore
);
```

#### 6.3 Member 엔티티에 익명화 메서드 추가

**파일**: `member/domain/entity/Member.java`

```java
/**
 * 개인정보 파기 시 회원 정보 익명화
 * 감사 로그 추적을 위해 member 행은 유지하되, 개인정보는 삭제
 */
public void anonymize() {
    this.email = "deleted_" + this.id + "@deleted.local";
    this.nickname = "탈퇴회원_" + this.id;
    this.passwordHash = "DELETED";
    this.status = MemberStatus.WITHDRAWN;  // 상태 유지
}
```

#### 6.4 DTO 생성

**파일**: `member/dto/CleanupWithdrawnRequest.java`

```java
package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;

public record CleanupWithdrawnRequest(
        @Schema(description = "보존 기간 (일)", example = "30", defaultValue = "30")
        @Min(value = 1, message = "보존 기간은 최소 1일 이상이어야 합니다")
        Integer retentionDays
) {
    // 기본값 30일
    public CleanupWithdrawnRequest {
        if (retentionDays == null) {
            retentionDays = 30;
        }
    }
}
```

**파일**: `member/dto/CleanupWithdrawnResponse.java`

```java
package com.membership.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record CleanupWithdrawnResponse(
        @Schema(description = "파기된 회원 수", example = "5")
        int deletedCount,

        @Schema(description = "파기 기준 시각", example = "2024-05-07T00:00:00")
        String thresholdDate,

        @Schema(description = "처리 메시지", example = "5명의 탈퇴 회원 개인정보가 파기되었습니다.")
        String message
) {
}
```

#### 6.5 AdminMemberService 메서드 추가

**파일**: `member/service/AdminMemberService.java`

```java
@Value("${member.withdrawal-retention-days:30}")
private int withdrawalRetentionDays;

/**
 * 탈퇴 후 일정 기간 경과한 회원의 개인정보 파기
 *
 * @param retentionDays 보존 기간 (null이면 기본값 30일)
 * @return 파기된 회원 수
 */
@Transactional
public CleanupWithdrawnResponse cleanupWithdrawnMembers(Integer retentionDays) {
    int days = (retentionDays != null) ? retentionDays : withdrawalRetentionDays;
    LocalDateTime threshold = LocalDateTime.now().minusDays(days);

    // 파기 대상 조회 (WITHDRAWN 상태이고 withdrawn_at이 기준일 이전)
    List<Member> expiredMembers = memberRepository
            .findByStatusAndWithdrawnAtBefore(MemberStatus.WITHDRAWN, threshold);

    log.info("Found {} expired withdrawn members (threshold: {})",
             expiredMembers.size(), threshold);

    for (Member member : expiredMembers) {
        // 1. 개인정보 삭제 (member_privacy)
        memberPrivacyRepository.deleteById(member.getId());

        // 2. 회원 정보 익명화 (member)
        member.anonymize();

        // 3. 캐시 무효화 (혹시 남아있을 수 있음)
        memberCacheService.evict(member.getId());

        log.info("Deleted member privacy and anonymized member. memberId={}, withdrawnAt={}",
                 member.getId(), member.getWithdrawnAt());
    }

    String message = String.format("%d명의 탈퇴 회원 개인정보가 파기되었습니다.", expiredMembers.size());

    return new CleanupWithdrawnResponse(
            expiredMembers.size(),
            threshold.toString(),
            message
    );
}
```

#### 6.6 Controller 엔드포인트 추가

**파일**: `member/controller/AdminMemberController.java`

```java
@Operation(
        summary = "탈퇴 회원 개인정보 파기",
        description = """
                탈퇴 후 일정 기간(기본 30일) 경과한 회원의 개인정보를 파기합니다.

                **처리 내용:**
                - member_privacy 테이블 레코드 삭제
                - member 테이블 정보 익명화 (email, nickname, password)
                - 감사 추적을 위해 member 행은 유지

                **권한**: MEMBER_DELETE

                **개인정보보호법 제21조 준수**
                """,
        security = @SecurityRequirement(name = "bearerAuth")
)
@PostMapping("/cleanup-withdrawn")
@PreAuthorize("hasAuthority('MEMBER_DELETE')")
@RateLimit(type = "general")
public ResponseEntity<ApiResponse<CleanupWithdrawnResponse>> cleanupWithdrawnMembers(
        @Valid @RequestBody(required = false) CleanupWithdrawnRequest request
) {
    Integer retentionDays = (request != null) ? request.retentionDays() : null;
    return ResponseEntity.ok(ApiResponse.success(
            adminMemberService.cleanupWithdrawnMembers(retentionDays)
    ));
}
```

#### 6.7 완료 기준

- [ ] Repository에 `findByStatusAndWithdrawnAtBefore()` 추가
- [ ] Member 엔티티에 `anonymize()` 메서드 추가
- [ ] CleanupWithdrawnRequest, CleanupWithdrawnResponse DTO 생성
- [ ] AdminMemberService.cleanupWithdrawnMembers() 구현
- [ ] AdminMemberController에 POST /admin/members/cleanup-withdrawn 추가
- [ ] Swagger에서 API 테스트 가능
- [ ] 30일 이전 탈퇴 회원 파기 확인
- [ ] member_privacy 삭제, member 익명화 확인

---

## 4. 테스트

### 4.1 역할 변경 테스트

```java
@Test
void changeRole_success() {
    // given
    Member member = createMember(MemberRole.USER);
    RoleChangeRequest request = new RoleChangeRequest(MemberRole.ADMIN, "CS팀 승인");

    // when
    RoleChangeResponse response = adminMemberService.changeRole(
            member.getId(), adminId, request, "127.0.0.1"
    );

    // then
    assertThat(response.currentRole()).isEqualTo(MemberRole.ADMIN);
    assertThat(response.previousRole()).isEqualTo(MemberRole.USER);
}

@Test
void changeRole_selfChange_fail() {
    // given
    Member member = createMember(MemberRole.USER);

    // when & then
    assertThatThrownBy(() ->
            adminMemberService.changeRole(member.getId(), member.getId(), request, "127.0.0.1")
    ).isInstanceOf(BusinessException.class);
}
```

### 4.2 강제 로그아웃 테스트

```java
@Test
void forceLogout_success() {
    // given
    Member member = createMemberWithSessions(3);
    ForceLogoutRequest request = new ForceLogoutRequest("보안 이슈");

    // when
    ForceLogoutResponse response = adminMemberService.forceLogout(
            member.getId(), adminId, request, "127.0.0.1"
    );

    // then
    assertThat(response.revokedSessionCount()).isEqualTo(3);
}
```

### 4.3 잠금 해제 테스트

```java
@Test
void unlockAccount_success() {
    // given
    Member member = createLockedMember();
    UnlockAccountRequest request = new UnlockAccountRequest("본인 확인 완료");

    // when
    UnlockAccountResponse response = adminMemberService.unlockAccount(
            member.getId(), adminId, request, "127.0.0.1"
    );

    // then
    assertThat(response.status()).isEqualTo("ACTIVE");
}

@Test
void unlockAccount_notLocked_fail() {
    // given
    Member member = createMember(MemberStatus.ACTIVE);

    // when & then
    assertThatThrownBy(() ->
            adminMemberService.unlockAccount(member.getId(), adminId, request, "127.0.0.1")
    ).isInstanceOf(BusinessException.class);
}
```

---

## 체크리스트

### Step 1: 역할 변경 API

- [ ] `Permission.java`에 `MEMBER_ROLE_CHANGE`, `MEMBER_SESSION_MANAGE` 추가
- [ ] `MemberRole.java`의 ADMIN에 새 권한 추가
- [ ] `AuditAction.java`에 `ROLE_CHANGED`, `FORCE_LOGOUT`, `ACCOUNT_UNLOCKED` 추가
- [ ] `RoleChangeRequest.java` 생성
- [ ] `RoleChangeResponse.java` 생성
- [ ] `MemberRoleChangedEvent.java` 생성
- [ ] `Member.java`에 `changeRole()` 메서드 추가
- [ ] `AdminMemberService.java`에 `changeRole()` 메서드 추가
- [ ] `AdminMemberController.java`에 `PATCH /{memberId}/role` 엔드포인트 추가
- [ ] `AuditEventListener.java`에 `handleMemberRoleChanged()` 추가
- [ ] 테스트 작성

### Step 2: 강제 로그아웃 API

- [ ] `ForceLogoutRequest.java` 생성
- [ ] `ForceLogoutResponse.java` 생성
- [ ] `MemberForceLogoutEvent.java` 생성
- [ ] `AdminMemberService.java`에 `forceLogout()` 메서드 추가
- [ ] `AdminMemberController.java`에 `POST /{memberId}/force-logout` 엔드포인트 추가
- [ ] `AuditEventListener.java`에 `handleMemberForceLogout()` 추가
- [ ] 테스트 작성

### Step 3: 잠금 해제 API

- [ ] `UnlockAccountRequest.java` 생성
- [ ] `UnlockAccountResponse.java` 생성
- [ ] `AccountUnlockedEvent.java` 생성
- [ ] `Member.java`에 `unlock()` 메서드 추가
- [ ] `AdminMemberService.java`에 `unlockAccount()` 메서드 추가
- [ ] `AdminMemberController.java`에 `POST /{memberId}/unlock` 엔드포인트 추가
- [ ] `AuditEventListener.java`에 `handleAccountUnlocked()` 추가
- [ ] 테스트 작성

### Step 4: 감사 로그 검색 확장

- [ ] `AuditLogSearchCondition.java` 생성
- [ ] `AuditLogQueryRepository.java`에 `searchAuditLogs()` 메서드 추가
- [ ] `AuditLogService.java`에 `searchAuditLogs()` 메서드 추가
- [ ] `AdminAuditController.java` 생성 또는 `AdminMemberController`에 `GET /audit-logs` 추가
- [ ] 테스트 작성

### Step 5: 활성 세션 조회 API

- [ ] `SessionManagementService.java`에 `getUserSessions()`, `getSessionMetadata()` 메서드 추가
- [ ] `SessionResponse.java` 생성
- [ ] `SessionListResponse.java` 생성
- [ ] `AdminMemberService.java`에 `getUserSessions()` 메서드 추가
- [ ] `AdminMemberController.java`에 `GET /{memberId}/sessions` 엔드포인트 추가

### 최종 검증

- [ ] 애플리케이션 실행 확인
- [ ] Swagger UI에서 새 API 확인
- [ ] 전체 테스트 실행: `./gradlew test`
- [ ] 빌드 확인: `./gradlew build`

---

## 주의사항

### 자기 자신의 역할 변경 방지

```java
if (memberId.equals(actorId)) {
    throw new BusinessException(ErrorCode.COMMON_004); // 권한 없음
}
```

### Event Listener의 트랜잭션 분리

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
```

비즈니스 로직이 성공한 후에만 감사 로그를 기록합니다. 감사 로그 실패가 비즈니스 로직을 롤백하지 않도록 분리합니다.

### Redis 로그인 실패 카운트 초기화

잠금 해제 시 `LoginAttemptService`를 주입받아 카운트를 초기화합니다:

```java
@Service
public class AdminMemberService {
    private final LoginAttemptService loginAttemptService;

    public UnlockAccountResponse unlockAccount(...) {
        // ...
        loginAttemptService.resetAttempts(member.getEmail());
        // ...
    }
}
```

### Permission과 MemberRole 동기화

새 Permission을 추가할 때마다 MemberRole의 ADMIN에도 추가해야 합니다.
