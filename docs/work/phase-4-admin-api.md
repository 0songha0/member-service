# Phase 4: Admin API 구현

> 목표: 관리자 회원 관리 API — 목록 조회(QueryDSL), 상세/민감정보 조회, 상태 변경, 감사 로그 조회
> 선행 조건: Phase 3 완료 (핵심 API, Member/Auth 서비스)
> Phase 5와 병렬 진행 가능

---

## Admin API 권한 설정

**URL 패턴:** `/api/v1/admin/**`

**접근 제어 2단계:**

### 1단계: SecurityConfig (URL 패턴)
```java
.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
```
→ ADMIN 역할 없으면 **403 Forbidden**

### 2단계: @PreAuthorize (세분화된 권한)
```java
@PreAuthorize("hasAuthority('MEMBER_SENSITIVE_READ')")
```
→ ADMIN이어도 특정 권한 없으면 **403 Forbidden**

---

**Permission 종류:**

| Permission | 설명 | 적용 API |
|-----------|------|----------|
| `MEMBER_READ` | 회원 목록/상세 조회 | `/admin/members`, `/admin/members/{id}` |
| `MEMBER_WRITE` | 회원 정보 수정 | (미사용, 미래 확장용) |
| `MEMBER_DELETE` | 회원 삭제 | (미사용, 미래 확장용) |
| `MEMBER_SENSITIVE_READ` | 민감정보 원본 조회 | `/admin/members/{id}/sensitive` |
| `MEMBER_STATUS_CHANGE` | 회원 상태 변경 | `/admin/members/{id}/status` |
| `MEMBER_ROLE_CHANGE` | 역할 변경 (USER ↔ ADMIN) | `/admin/members/{id}/role` |
| `MEMBER_SESSION_MANAGE` | 세션 조회, 강제 로그아웃 | `/admin/members/{id}/force-logout`, `/admin/members/{id}/sessions` |
| `AUDIT_LOG_READ` | 감사 로그 조회 | `/admin/members/{id}/audit-logs`, `/admin/audit-logs` |

---

**Controller 구현 예시:**
```java
@RestController
@RequestMapping("/api/v1/admin/members")
public class AdminMemberController {

    @GetMapping
    @PreAuthorize("hasAuthority('MEMBER_READ')")  // 회원 조회 권한
    public ResponseEntity<?> getMembers(...) { ... }

    @GetMapping("/{memberId}")
    @PreAuthorize("hasAuthority('MEMBER_READ')")
    public ResponseEntity<?> getMemberDetail(...) { ... }

    @GetMapping("/{memberId}/sensitive")
    @PreAuthorize("hasAuthority('MEMBER_SENSITIVE_READ')")  // 민감정보 조회 권한
    public ResponseEntity<?> getSensitiveInfo(
            @PathVariable Long memberId,
            @AuthenticationPrincipal Long adminId) {  // 감사 로그용

        // adminId: 조회를 수행한 관리자 ID (audit_log.actor_id에 기록)
        return adminMemberService.getSensitiveInfo(memberId, adminId);
    }

    @PatchMapping("/{memberId}/status")
    @PreAuthorize("hasAuthority('MEMBER_STATUS_CHANGE')")  // 상태 변경 권한
    public ResponseEntity<?> changeStatus(...) { ... }

    @GetMapping("/{memberId}/audit-logs")
    @PreAuthorize("hasAuthority('AUDIT_LOG_READ')")  // 감사 로그 조회 권한
    public ResponseEntity<?> getAuditLogs(...) { ... }
}
```

---

**인가 실패 시:**
- **1단계 실패**: USER 역할로 `/admin/**` 접근 → **403 Forbidden** (SecurityConfig)
- **2단계 실패**: ADMIN이지만 특정 권한 없음 → **403 Forbidden** (@PreAuthorize)

**장점:**
- 최소 권한 원칙 (Principle of Least Privilege)
- 미래 확장 가능 (MANAGER 역할 추가 시 일부 권한만 부여)
- 감사 추적 명확화 (어떤 권한으로 어떤 작업을 했는지)

---

## Step 4-1. Admin DTO 정의

- [ ] `member/dto/AdminMemberListResponse.java` (목록 조회 항목)

```java
public record AdminMemberListResponse(
    Long memberId,
    String email,           // 마스킹
    String nickname,
    String name,            // 마스킹
    String role,
    String status,
    LocalDateTime lastLoginAt,
    LocalDateTime createdAt
) {}
```

- [ ] `member/dto/AdminMemberDetailResponse.java` (상세 조회)

```java
public record AdminMemberDetailResponse(
    Long memberId,
    String email,           // 마스킹
    String nickname,
    String name,            // 마스킹
    String phone,           // 마스킹
    String birthDate,       // 마스킹
    String role,
    String status,
    LocalDateTime lastLoginAt,
    LocalDateTime createdAt,
    LocalDateTime updatedAt
) {}
```

- [ ] `member/dto/MemberSensitiveResponse.java` (민감정보 원본)

```java
public record MemberSensitiveResponse(
    Long memberId,
    String email,       // 원본
    String name,        // 원본
    String phone,       // 원본
    String birthDate    // 원본
) {}
```

- [ ] `member/dto/StatusChangeRequest.java`

```java
public record StatusChangeRequest(
    @NotNull MemberStatus status,
    @NotBlank String reason
) {}
```

- [ ] `member/dto/StatusChangeResponse.java`

```java
public record StatusChangeResponse(
    Long memberId,
    String beforeStatus,
    String afterStatus,
    String reason,
    LocalDateTime updatedAt
) {}
```

- [ ] `member/dto/MemberSearchCondition.java` (검색 조건)

```java
public record MemberSearchCondition(
    MemberStatus status,
    MemberRole role,
    String email,
    String nickname,
    LocalDate startDate,
    LocalDate endDate
) {}
```

- [ ] `audit/dto/AuditLogResponse.java`

```java
public record AuditLogResponse(
    Long id,
    Long actorId,
    String actorRole,
    String action,
    Object detail,          // JSON 역직렬화된 객체
    String ipAddress,
    LocalDateTime createdAt
) {}
```

---

## Step 4-2. QueryDSL 설정 + MemberQueryRepository

### 4-2-a. QueryDSL Gradle 설정

- [ ] `build.gradle`에 QueryDSL APT 설정 확인

```groovy
// annotationProcessor로 Q클래스 생성
annotationProcessor "com.querydsl:querydsl-apt:${queryDslVersion}:jakarta"
annotationProcessor "jakarta.annotation:jakarta.annotation-api"
annotationProcessor "jakarta.persistence:jakarta.persistence-api"
```

- [ ] Q클래스 생성 확인 (`./gradlew compileJava` 후 `QMember`, `QMemberPrivacy`, `QAuditLog` 존재)

### 4-2-b. QueryDSL Config

- [ ] `common/config/QueryDslConfig.java`

```java
@Configuration
public class QueryDslConfig {
    @Bean
    public JPAQueryFactory jpaQueryFactory(EntityManager em) {
        return new JPAQueryFactory(em);
    }
}
```

### 4-2-c. MemberQueryRepository

- [ ] `member/domain/repository/MemberQueryRepository.java`

```java
@Repository
@RequiredArgsConstructor
public class MemberQueryRepository {

    private final JPAQueryFactory queryFactory;

    public Page<Member> searchMembers(MemberSearchCondition condition, Pageable pageable) {
        // 동적 조건 생성
        BooleanBuilder builder = new BooleanBuilder();

        if (condition.status() != null)
            builder.and(member.status.eq(condition.status()));
        if (condition.role() != null)
            builder.and(member.role.eq(condition.role()));
        if (hasText(condition.email()))
            builder.and(member.email.containsIgnoreCase(condition.email()));
        if (hasText(condition.nickname()))
            builder.and(member.nickname.containsIgnoreCase(condition.nickname()));
        if (condition.startDate() != null)
            builder.and(member.createdAt.goe(condition.startDate().atStartOfDay()));
        if (condition.endDate() != null)
            builder.and(member.createdAt.lt(condition.endDate().plusDays(1).atStartOfDay()));

        // 데이터 조회
        List<Member> content = queryFactory
            .selectFrom(member)
            .where(builder)
            .orderBy(getOrderSpecifier(pageable))
            .offset(pageable.getOffset())
            .limit(pageable.getPageSize())
            .fetch();

        // 전체 카운트
        Long total = queryFactory
            .select(member.count())
            .from(member)
            .where(builder)
            .fetchOne();

        return new PageImpl<>(content, pageable, total != null ? total : 0L);
    }
}
```

### 정렬 처리

```
허용 정렬 필드: createdAt, lastLoginAt, nickname
기본값: createdAt DESC

허용되지 않는 정렬 필드 → 무시하고 기본 정렬 적용
```

### size 제한

```
pageable.getPageSize()가 100 초과 → 100으로 제한
Controller나 ArgumentResolver에서 처리
```

**완료 기준:** 다양한 조건 조합으로 검색 결과 정상 반환, 페이지네이션 동작

---

## Step 4-3. 회원 목록 조회 API

- [ ] `member/service/AdminMemberService.getMembers()`

```
1. MemberSearchCondition 구성
2. Pageable 생성 (size 최대 100 제한)
3. MemberQueryRepository.searchMembers() 호출
4. 결과를 AdminMemberListResponse로 변환 (마스킹 적용)
5. 페이지네이션 응답 구성
```

- [ ] `member/controller/AdminMemberController.getMembers()`

```java
@GetMapping
@PreAuthorize("hasAuthority('MEMBER_READ')")  // 회원 조회 권한
public ResponseEntity<ApiResponse<PageResponse<AdminMemberListResponse>>> getMembers(
        @RequestParam(required = false) MemberStatus status,
        @RequestParam(required = false) MemberRole role,
        @RequestParam(required = false) String email,
        @RequestParam(required = false) String nickname,
        @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate endDate,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(defaultValue = "createdAt,desc") String sort) {
    ...
}
```

**주의사항:**
- 모든 개인정보 마스킹 적용 (Admin도 기본 조회는 마스킹)
- email 검색은 정규화된 저장값 기준, 부분 검색 (LIKE %keyword%)
- 페이지네이션 응답 형식: `{ content, page, size, totalElements, totalPages }`

**완료 기준:** 다양한 필터/정렬 조합 테스트, 페이지네이션 정상

---

## Step 4-4. 회원 상세 조회 API

- [ ] `member/service/AdminMemberService.getMemberDetail()`

```
1. memberId로 Member 조회 → MEMBER_005
2. MemberPrivacy fetch
3. 모든 민감정보 마스킹 적용
4. AdminMemberDetailResponse 반환
```

- [ ] `member/controller/AdminMemberController.getMemberDetail()`

```java
@GetMapping("/{memberId}")
@PreAuthorize("hasAuthority('MEMBER_READ')")  // 회원 조회 권한
public ResponseEntity<ApiResponse<AdminMemberDetailResponse>> getMemberDetail(
        @PathVariable Long memberId) {
    return ResponseEntity.ok(ApiResponse.success(adminMemberService.getMemberDetail(memberId)));
}
```

**완료 기준:** 회원 상세 조회 → 마스킹 확인, 없는 memberId → 404

---

## Step 4-5. 민감정보 조회 API

- [ ] `member/service/AdminMemberService.getMemberSensitive()`

```
1. memberId로 Member + MemberPrivacy 조회 → MEMBER_005
2. 복호화된 원본 정보로 응답 구성 (마스킹 없음)
3. MemberSensitiveInfoViewedEvent 발행
   - actorId: 현재 Admin의 userId
   - targetMemberId: 조회 대상
   - viewedFields: ["name", "phone", "birthDate"]
4. MemberSensitiveResponse 반환
```

- [ ] `member/controller/AdminMemberController.getMemberSensitive()`

```java
@GetMapping("/{memberId}/sensitive")
@PreAuthorize("hasAuthority('MEMBER_SENSITIVE_READ')")  // 민감정보 조회 권한
public ResponseEntity<ApiResponse<MemberSensitiveResponse>> getMemberSensitive(
        @PathVariable Long memberId,
        @AuthenticationPrincipal Long adminId) {  // 감사 로그용

    // adminId: 민감정보를 조회한 관리자 ID (audit_log.actor_id에 기록)
    return ResponseEntity.ok(ApiResponse.success(
        adminMemberService.getMemberSensitive(memberId, adminId)));
}
```

**주의사항:**
- 이 API의 응답은 캐시하지 않음
- **@AuthenticationPrincipal Long adminId**: 조회를 수행한 관리자 ID (감사 로그용)
- 감사 로그 기록은 필수 (누가, 언제, 누구의 정보를 조회했는지)
- 이벤트 발행은 Phase 5에서 리스너를 연결하면 자동으로 감사 로그 저장

**완료 기준:** 원본 개인정보 반환 확인, 감사 이벤트 발행 확인

---

## Step 4-6. 회원 상태 변경 API

- [ ] `member/service/AdminMemberService.changeStatus()`

### 상태 전이 검증

```java
// 허용되는 전이 맵
Map<MemberStatus, Set<MemberStatus>> ALLOWED_TRANSITIONS = Map.of(
    ACTIVE,    Set.of(SUSPENDED),
    SUSPENDED, Set.of(ACTIVE),
    LOCKED,    Set.of(ACTIVE),
    DORMANT,   Set.of(ACTIVE)
);
```

### 비즈니스 로직 순서

```
1. memberId로 Member 조회 → MEMBER_005
2. 현재 status가 WITHDRAWN → MEMBER_007
3. 상태 전이 검증 (ALLOWED_TRANSITIONS) → MEMBER_006
4. 상태 변경:
   a. member.status = newStatus
   b. 부수 효과:
      - LOCKED → ACTIVE: locked_until = null
      - ACTIVE → SUSPENDED: 해당 사용자 모든 Refresh Token 폐기
   c. DB 저장
5. MemberStatusChangedEvent 발행
   - actorId, targetMemberId, beforeStatus, afterStatus, reason
6. StatusChangeResponse 반환
```

- [ ] `member/controller/AdminMemberController.changeStatus()`

```java
@PatchMapping("/{memberId}/status")
@PreAuthorize("hasAuthority('MEMBER_STATUS_CHANGE')")  // 상태 변경 권한
public ResponseEntity<ApiResponse<StatusChangeResponse>> changeStatus(
        @PathVariable Long memberId,
        @AuthenticationPrincipal Long adminId,  // 감사 로그용
        @Valid @RequestBody StatusChangeRequest request) {
    return ResponseEntity.ok(ApiResponse.success(
        adminMemberService.changeStatus(memberId, adminId, request)));
}
```

**주의사항:**
- `reason`은 필수 — 모든 상태 변경에 사유를 기록
- SUSPENDED 변경 시 즉시 세션 폐기 (보안 조치)
- LOCKED → ACTIVE 시 `locked_until` null 초기화 필수

**완료 기준:** 허용 전이 성공, 비허용 전이 → 400, WITHDRAWN → 400, 세션 폐기 확인

---

## Step 4-7. 감사 로그 조회 API

- [ ] `audit/service/AuditLogService.getAuditLogs()` (또는 AdminMemberService에서 처리)

```
1. memberId로 Member 존재 확인 → MEMBER_005
   (WITHDRAWN이어도 member 행은 존재하므로 정상 조회)
2. AuditLogRepository에서 targetMemberId 기준 조회
   - 필터: action, startDate, endDate (optional)
   - 페이지네이션 적용
3. detail 필드: TEXT(JSON 문자열) → JSON 객체로 역직렬화
4. AuditLogResponse 목록 + 페이지네이션 응답 반환
```

- [ ] `member/controller/AdminMemberController.getAuditLogs()`

```java
@GetMapping("/{memberId}/audit-logs")
@PreAuthorize("hasAuthority('AUDIT_LOG_READ')")  // 감사 로그 조회 권한
public ResponseEntity<ApiResponse<PageResponse<AuditLogResponse>>> getAuditLogs(
        @PathVariable Long memberId,
        @RequestParam(required = false) String action,
        @RequestParam(required = false) @DateTimeFormat(iso = DATE_TIME) LocalDateTime startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DATE_TIME) LocalDateTime endDate,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size) {
    ...
}
```

### detail JSON 역직렬화

```
DB에서 읽은 detail(String) → ObjectMapper.readValue(detail, Map.class)
→ API 응답에서는 JSON 객체로 반환
```

**완료 기준:** 특정 회원의 감사 로그 조회, 필터 정상 동작, 탈퇴 회원도 조회 가능

---

## Step 4-8. AdminMemberController 전체 구조

- [ ] `/api/v1/admin/members` 경로 매핑 확인

```java
@RestController
@RequestMapping("/api/v1/admin/members")
@RequiredArgsConstructor
public class AdminMemberController {

    private final AdminMemberService adminMemberService;

    @GetMapping                              // 목록 조회
    @GetMapping("/{memberId}")               // 상세 조회
    @GetMapping("/{memberId}/sensitive")     // 민감정보 조회
    @PatchMapping("/{memberId}/status")      // 상태 변경
    @GetMapping("/{memberId}/audit-logs")    // 감사 로그 조회
}
```

**접근 권한:** SecurityConfig에서 `/api/v1/admin/**` → `hasRole("ADMIN")`

---

## Phase 4 최종 체크리스트

- [ ] QueryDSL Q클래스 정상 생성
- [ ] 회원 목록 — 동적 검색 + 정렬 + 페이지네이션 정상
- [ ] 회원 상세 — 마스킹 적용
- [ ] 민감정보 — 원본 반환 + 감사 이벤트 발행
- [ ] 상태 변경 — 전이 규칙 검증 + 부수 효과 (세션 폐기, locked_until 초기화)
- [ ] 감사 로그 조회 — 필터 + 페이지네이션 + detail JSON 역직렬화
- [ ] 모든 Admin API는 ADMIN 역할만 접근 가능
- [ ] USER 역할로 Admin API 접근 → 403
