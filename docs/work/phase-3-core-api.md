# Phase 3: 핵심 API 구현

> 목표: Auth API (회원가입, 로그인, 토큰 재발급, 로그아웃) + Member API (내 정보 관리) 구현
> 선행 조건: Phase 2 완료 (JWT, Security, 암호화, 마스킹)

---

## Step 3-1. Auth DTO 정의

- [ ] `auth/dto/SignupRequest.java`

```java
public record SignupRequest(
    @NotBlank @Email @Size(max = 255)
    String email,

    @NotBlank @Pattern(regexp = "정규식: 8자 이상, 영문 대소문자+숫자+특수문자 각 1개")
    String password,

    @NotBlank @Size(min = 2, max = 20) @Pattern(regexp = "한글/영문/숫자")
    String nickname,

    @NotBlank @Size(min = 2, max = 50)
    String name,

    @NotBlank @Pattern(regexp = "^\\d{10,11}$")
    String phone,

    @NotNull @Past
    LocalDate birthDate
) {}
```

- [ ] `auth/dto/LoginRequest.java`

```java
public record LoginRequest(
    @NotBlank String email,
    @NotBlank String password
) {}
```

- [ ] `auth/dto/TokenResponse.java`

```java
public record TokenResponse(
    String accessToken,
    String refreshToken,
    String tokenType,    // "Bearer"
    long expiresIn       // 900
) {}
```

- [ ] `auth/dto/TokenReissueRequest.java`

```java
public record TokenReissueRequest(
    @NotBlank String refreshToken
) {}
```

- [ ] `auth/dto/LogoutRequest.java`

```java
public record LogoutRequest(
    @NotBlank String refreshToken
) {}
```

---

## Step 3-2. 회원가입 API

- [ ] `member/service/MemberService.signup()`

### 비즈니스 로직 순서

```
1. 이메일 정규화 (trim + toLowerCase)
2. 이메일 중복 확인 → MEMBER_001
3. 닉네임 중복 확인 → MEMBER_002
4. 전화번호 해시 생성 및 중복 확인 → MEMBER_010
5. 비밀번호 BCrypt 해싱
6. Member 엔티티 생성 (role=USER, status=ACTIVE)
7. MemberPrivacy 엔티티 생성 (name, phone, phoneHash, birthDate 암호화)
8. DB 저장 (Member + MemberPrivacy, @Transactional)
9. 응답 DTO 반환 (memberId, 마스킹된 email, nickname)
```

- [ ] `auth/controller/AuthController.signup()`

```java
@PostMapping("/signup")
public ResponseEntity<ApiResponse<SignupResponse>> signup(@Valid @RequestBody SignupRequest request) {
    SignupResponse response = memberService.signup(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
}
```

**주의사항:**
- 응답은 `201 Created`
- 응답의 email은 마스킹 처리 (`us***@example.com`)
- AuthController에서 요청 수신 → MemberService에 위임

**완료 기준:** 회원가입 → DB 저장 확인, 중복 이메일/닉네임/전화번호 → 409 에러

---

## Step 3-3. 로그인 API

- [ ] `auth/service/AuthService.login()`

### 비즈니스 로직 순서

```
1. 이메일 정규화 (trim + toLowerCase)
2. 회원 조회 (findByEmail)
   - 없으면 → AUTH_001 (이메일/비밀번호 구분하지 않음)
3. 상태 확인
   - WITHDRAWN → AUTH_003
   - SUSPENDED → AUTH_004
   - LOCKED → locked_until 확인
     - 경과 → 자동 해제 (status=ACTIVE, locked_until=null, DB 저장)
     - 미경과 → AUTH_002
4. 로그인 시도 횟수 확인 (LoginAttemptService)
   - 5회 초과 → member.status=LOCKED, locked_until=NOW()+30분, DB 저장 → AUTH_002
5. 비밀번호 검증 (BCrypt matches)
   - 실패 → increaseFailCount() → AUTH_001
6. 로그인 성공 처리:
   a. resetFailCount() (Redis 카운터 초기화)
   b. DORMANT 상태면 → ACTIVE로 전환 (자동 복귀)
   c. lastLoginAt = NOW() → DB 저장
   d. Access Token + Refresh Token 생성
   e. Refresh Token Redis 저장:
      - SET refresh:{jti} → JSON{userId, deviceInfo, issuedAt, expiresAt}, TTL 7일
      - SADD user_sessions:{userId} → jti
   f. LoginHistory 저장 (result=SUCCESS, member_id=회원ID)
7. TokenResponse 반환

* 각 실패 시점에서도 LoginHistory 저장:
  - 회원 없음 → result=FAIL_NOT_FOUND, member_id=null
  - WITHDRAWN → result=FAIL_WITHDRAWN
  - SUSPENDED → result=FAIL_SUSPENDED
  - LOCKED → result=FAIL_LOCKED
  - 비밀번호 실패 → result=FAIL_PASSWORD
```

- [ ] `auth/controller/AuthController.login()`

```java
@PostMapping("/login")
public ResponseEntity<ApiResponse<TokenResponse>> login(
        @Valid @RequestBody LoginRequest request,
        HttpServletResponse response) {

    TokenResponse tokenResponse = authService.login(request);

    // Refresh Token을 HttpOnly Cookie로 설정
    Cookie refreshTokenCookie = createRefreshTokenCookie(tokenResponse.refreshToken());
    response.addCookie(refreshTokenCookie);

    // 응답 DTO에서는 Refresh Token 제외 (Cookie로 전송됨)
    TokenResponse responseDto = new TokenResponse(
        tokenResponse.accessToken(),
        null,  // refreshToken은 Cookie로 전송하므로 null
        tokenResponse.tokenType(),
        tokenResponse.expiresIn()
    );

    return ResponseEntity.ok(ApiResponse.success(responseDto));
}

private Cookie createRefreshTokenCookie(String refreshToken) {
    Cookie cookie = new Cookie("refreshToken", refreshToken);
    cookie.setHttpOnly(true);    // JavaScript 접근 차단 (XSS 방어)
    cookie.setSecure(true);       // HTTPS에서만 전송
    cookie.setPath("/api/v1/auth");  // 인증 API에만 전송
    cookie.setMaxAge(7 * 24 * 60 * 60);  // 7일 (초 단위)
    cookie.setAttribute("SameSite", "Strict");  // CSRF 방어
    return cookie;
}
```

**주의사항:**
- AUTH_001: 이메일 없음과 비밀번호 틀림을 구분하지 않음 (보안)
- 휴면(DORMANT) → ACTIVE 자동 전환 후 토큰 발급
- LOCKED 상태에서 locked_until 경과 → 자동 ACTIVE 전환 후 계속 진행
- **Refresh Token은 HttpOnly Cookie로 전송** (JSON 응답에 포함 안 함)
- **Access Token은 JSON 응답** (클라이언트가 LocalStorage 저장)

**완료 기준:** 정상 로그인 → 토큰 발급 + login_history(SUCCESS) 생성, 각 상태별 에러 응답 + login_history(FAIL_*) 생성 확인

---

## Step 3-4. 토큰 재발급 API

- [ ] `auth/service/AuthService.reissue()`

### 3-4-a. Race Condition 대응 (중요!)

**문제:** Redis 조회(`hasKey`)와 삭제(`delete`) 사이에 다른 요청이 끼어들면 정상 재시도를 공격으로 오판

**해결:** Redis Lua Script로 EXISTS + DEL을 원자적으로 처리

- [ ] `auth/service/TokenRotationService.java` 생성

```java
@Service
@RequiredArgsConstructor
public class TokenRotationService {
    private final RedisTemplate<String, String> redisTemplate;

    // Lua Script: EXISTS + GET + DEL을 원자적으로 실행
    private static final String GET_AND_DELETE_SCRIPT = """
        local key = KEYS[1]
        if redis.call('EXISTS', key) == 1 then
            local value = redis.call('GET', key)
            redis.call('DEL', key)
            return value
        else
            return nil
        end
        """;

    /**
     * Refresh Token 메타데이터를 원자적으로 조회 및 삭제
     * @return 메타데이터 JSON (없으면 null → 재사용)
     */
    public String getAndDeleteRefreshToken(String jti) {
        DefaultRedisScript<String> script = new DefaultRedisScript<>(
            GET_AND_DELETE_SCRIPT,
            String.class
        );

        return redisTemplate.execute(
            script,
            Collections.singletonList("refresh:" + jti)
        );
    }
}
```

### 3-4-b. 비즈니스 로직 순서 (Refresh Token Rotation + 재사용 감지)

```
1. Refresh Token 파싱
   - 서명 검증 실패 → AUTH_005
   - 만료 → AUTH_006
   - type claim이 "refresh"가 아님 → AUTH_005
2. jti 추출
3. TokenRotationService.getAndDeleteRefreshToken(jti) 호출 ← 원자적 처리!
   - 반환값이 null이면 → 재사용 감지!
     a. userId 추출 (토큰 claims에서)
     b. user_sessions:{userId} Set의 모든 jti에 대해 refresh:{jti} DEL
     c. user_sessions:{userId} DEL
     d. TokenReuseDetectedEvent 발행 (감사 로그)
     e. AUTH_007 반환
4. 메타데이터에서 userId 추출 및 검증
   - 토큰의 sub와 메타데이터의 userId가 불일치 → AUTH_005
5. user_sessions:{userId}에서 jti 제거
   - SREM user_sessions:{userId} → jti
6. 새 토큰 발급:
   a. 새 Access Token + 새 Refresh Token (새 jti) 생성
   b. SET refresh:{newJti} → JSON, TTL 7일
   c. SADD user_sessions:{userId} → newJti
7. TokenResponse 반환
```

- [ ] `auth/controller/AuthController.reissue()`

```java
@PostMapping("/reissue")
public ResponseEntity<ApiResponse<TokenResponse>> reissue(
        HttpServletRequest request,
        HttpServletResponse response) {

    // Cookie에서 Refresh Token 추출
    String refreshToken = extractRefreshTokenFromCookie(request);
    if (refreshToken == null) {
        throw new BusinessException(ErrorCode.AUTH_005);  // Refresh Token 없음
    }

    TokenResponse tokenResponse = authService.reissue(refreshToken);

    // 새 Refresh Token을 HttpOnly Cookie로 설정
    Cookie refreshTokenCookie = createRefreshTokenCookie(tokenResponse.refreshToken());
    response.addCookie(refreshTokenCookie);

    // 응답 DTO에서는 Refresh Token 제외
    TokenResponse responseDto = new TokenResponse(
        tokenResponse.accessToken(),
        null,  // refreshToken은 Cookie로 전송
        tokenResponse.tokenType(),
        tokenResponse.expiresIn()
    );

    return ResponseEntity.ok(ApiResponse.success(responseDto));
}

private String extractRefreshTokenFromCookie(HttpServletRequest request) {
    Cookie[] cookies = request.getCookies();
    if (cookies == null) {
        return null;
    }

    return Arrays.stream(cookies)
        .filter(c -> "refreshToken".equals(c.getName()))
        .findFirst()
        .map(Cookie::getValue)
        .orElse(null);
}
```

**주의사항:**
- 이 API는 permitAll (access token 만료 상태에서 호출)
- 재사용 감지 시 전체 세션 폐기가 핵심 보안 메커니즘
- **반드시 TokenRotationService의 Lua Script 사용** (Race Condition 방지)
- **Refresh Token은 Cookie에서 자동 전송됨** (Request Body 불필요)
- AuthService.reissue()는 String refreshToken을 파라미터로 받도록 수정 필요

**완료 기준:**
- 정상 rotation 동작 확인
- 이미 사용된 refresh token 재사용 시 전체 세션 폐기 확인
- **동시 재발급 요청 시 정상 처리 확인** (한 요청만 성공, 다른 요청은 실패하되 세션 폐기 안 됨)

---

## Step 3-5. 로그아웃 / 전체 로그아웃 API

### 3-5-a. 로그아웃

- [ ] `auth/service/AuthService.logout()`

```
1. Refresh Token 파싱 → jti, userId 추출
2. Access Token의 userId와 Refresh Token의 userId 비교
   - 불일치 → AUTH_005 (다른 사용자의 토큰 사용 시도)
3. Redis 정리:
   a. DEL refresh:{jti}
   b. SREM user_sessions:{userId} → jti
```

- [ ] `auth/controller/AuthController.logout()`

```java
@PostMapping("/logout")
public ResponseEntity<Void> logout(
        @AuthenticationPrincipal Long userId,
        HttpServletRequest request,
        HttpServletResponse response) {

    // Cookie에서 Refresh Token 추출
    String refreshToken = extractRefreshTokenFromCookie(request);
    if (refreshToken == null) {
        throw new BusinessException(ErrorCode.AUTH_005);
    }

    authService.logout(userId, refreshToken);

    // Refresh Token Cookie 삭제
    Cookie cookie = new Cookie("refreshToken", null);
    cookie.setHttpOnly(true);
    cookie.setSecure(true);
    cookie.setPath("/api/v1/auth");
    cookie.setMaxAge(0);  // 즉시 삭제
    cookie.setAttribute("SameSite", "Strict");
    response.addCookie(cookie);

    return ResponseEntity.noContent().build();
}
```

**주의사항:**
- 응답: `204 No Content`
- access token의 userId는 SecurityContext에서 추출 (`@AuthenticationPrincipal`)
- refresh token의 userId는 토큰 claims에서 추출 → 두 값 비교
- **Cookie 삭제**: Max-Age=0으로 설정
- AuthService.logout()는 (Long userId, String refreshToken) 파라미터로 수정 필요

### 3-5-b. 전체 로그아웃

- [ ] `auth/service/AuthService.logoutAll()`

```
1. user_sessions:{userId} Set의 모든 jti 조회
2. 각 jti에 대해 refresh:{jti} DEL
3. user_sessions:{userId} DEL
4. 폐기된 세션 수 반환
```

- [ ] `auth/controller/AuthController.logoutAll()`

```java
@PostMapping("/logout-all")
public ResponseEntity<ApiResponse<LogoutAllResponse>> logoutAll(@AuthenticationPrincipal Long userId) {
    return ResponseEntity.ok(ApiResponse.success(authService.logoutAll(userId)));
}
```

**Lazy cleanup 적용:**
- user_sessions Set 순회 시, `refresh:{jti}` 존재 여부를 확인하여 이미 만료된 stale jti는 카운트에서 제외

**완료 기준:** 로그아웃 후 해당 refresh token 무효화, 전체 로그아웃 후 모든 세션 폐기 확인

---

## Step 3-6. Member DTO 정의

- [ ] `member/dto/MemberProfileResponse.java` (내 정보 조회 응답)

```java
public record MemberProfileResponse(
    Long memberId,
    String email,       // 마스킹
    String nickname,
    String name,        // 마스킹
    String phone,       // 마스킹
    String birthDate,   // 마스킹
    String role,
    String status,
    LocalDateTime createdAt
) {}
```

- [ ] `member/dto/UpdateNicknameRequest.java`

```java
public record UpdateNicknameRequest(
    @NotBlank @Size(min = 2, max = 20) @Pattern(regexp = "한글/영문/숫자")
    String nickname
) {}
```

- [ ] `member/dto/UpdatePrivacyRequest.java`

```java
public record UpdatePrivacyRequest(
    @Size(min = 2, max = 50) String name,          // optional
    @Pattern(regexp = "^\\d{10,11}$") String phone, // optional
    @Past LocalDate birthDate                        // optional
) {}
```

- [ ] `member/dto/ChangePasswordRequest.java`

```java
public record ChangePasswordRequest(
    @NotBlank String currentPassword,
    @NotBlank @Pattern(regexp = "비밀번호 정규식") String newPassword
) {}
```

- [ ] `member/dto/WithdrawRequest.java`

```java
public record WithdrawRequest(
    @NotBlank String password
) {}
```

---

## Step 3-7. 내 정보 조회 / 수정 API

> **중요:** 이 섹션부터 `@AuthenticationPrincipal`을 사용하여 현재 로그인한 사용자의 userId를 추출합니다.

**인가 방식:**
- `/members/me/**` API는 **본인만 접근 가능**
- JwtAuthenticationFilter에서 SecurityContext에 userId를 principal로 저장
- Controller에서 `@AuthenticationPrincipal Long userId`로 자동 주입
- Service는 전달받은 userId로 본인 데이터만 조회 (다른 사용자 접근 불가)

**예시:**
```java
@GetMapping("/me")
public ResponseEntity<ApiResponse<MemberProfileResponse>> getMyProfile(
        @AuthenticationPrincipal Long userId) {  // SecurityContext.principal 자동 주입

    // userId는 JWT에서 추출된 현재 로그인 사용자 ID
    return ResponseEntity.ok(ApiResponse.success(memberService.getMyProfile(userId)));
}
```

---

### 3-7-a. 내 정보 조회

- [ ] `member/service/MemberService.getMyProfile()`

```
1. memberId로 Member 조회 → MEMBER_005
2. MemberPrivacy fetch (Lazy 로딩 또는 별도 조회)
3. 모든 민감정보 마스킹 적용 (MaskingUtil)
4. MemberProfileResponse 반환
```

- [ ] `member/controller/MemberController.getMyProfile()`

```java
@GetMapping("/me")
public ResponseEntity<ApiResponse<MemberProfileResponse>> getMyProfile(@AuthenticationPrincipal Long userId) {
    return ResponseEntity.ok(ApiResponse.success(memberService.getMyProfile(userId)));
}
```

### 3-7-b. 닉네임 수정

- [ ] `member/service/MemberService.updateNickname()`

```
1. memberId로 Member 조회
2. 닉네임 중복 확인 → MEMBER_002
3. 닉네임 변경 → DB 저장
4. 캐시 무효화 (Phase 5에서 연결)
```

- [ ] `member/controller/MemberController.updateNickname()`

```java
@PatchMapping("/me")
public ResponseEntity<ApiResponse<UpdateNicknameResponse>> updateNickname(
        @AuthenticationPrincipal Long userId,
        @Valid @RequestBody UpdateNicknameRequest request) {
    return ResponseEntity.ok(ApiResponse.success(memberService.updateNickname(userId, request)));
}
```

### 3-7-c. 개인정보 수정

- [ ] `member/service/MemberService.updatePrivacy()`

```
1. memberId로 MemberPrivacy 조회
2. 전달된 필드만 업데이트 (null이 아닌 필드)
3. 유효성 검증은 DTO @Valid로 처리
4. DB 저장 (AesEncryptConverter가 자동 암호화)
5. 마스킹된 응답 반환
```

- [ ] `member/controller/MemberController.updatePrivacy()`

```java
@PatchMapping("/me/privacy")
public ResponseEntity<ApiResponse<UpdatePrivacyResponse>> updatePrivacy(
        @AuthenticationPrincipal Long userId,
        @Valid @RequestBody UpdatePrivacyRequest request) {
    return ResponseEntity.ok(ApiResponse.success(memberService.updatePrivacy(userId, request)));
}
```

**완료 기준:** 내 정보 조회 → 마스킹 확인, 닉네임/개인정보 수정 → DB 반영 확인

---

## Step 3-8. 비밀번호 변경 API

- [ ] `member/service/MemberService.changePassword()`

```
1. memberId로 Member 조회
2. 현재 비밀번호 검증 (BCrypt matches)
   - 불일치 → MEMBER_008
3. 새 비밀번호 = 현재 비밀번호 비교
   - 동일 → MEMBER_004
4. 새 비밀번호 BCrypt 해싱 → DB 저장
5. 전체 세션 폐기 (user_sessions 순회 → refresh 토큰 삭제)
6. PasswordChangedEvent 발행 (감사 로그, Phase 5에서 리스너 연결)
7. 응답: message + revokedSessionCount
```

- [ ] `member/controller/MemberController.changePassword()`

```java
@PutMapping("/me/password")
public ResponseEntity<ApiResponse<ChangePasswordResponse>> changePassword(
        @AuthenticationPrincipal Long userId,
        @Valid @RequestBody ChangePasswordRequest request) {
    return ResponseEntity.ok(ApiResponse.success(memberService.changePassword(userId, request)));
}
```

**완료 기준:** 비밀번호 변경 → 모든 세션 폐기, 이전 refresh token으로 reissue 실패 확인

---

## Step 3-9. 회원 탈퇴 API

- [ ] `member/service/MemberService.withdraw()`

```
1. memberId로 Member 조회
2. 비밀번호 확인 (BCrypt matches)
   - 불일치 → MEMBER_008
3. status = WITHDRAWN, withdrawnAt = NOW() 설정 → DB 저장
4. 모든 Refresh Token 폐기 (user_sessions 순회)
5. MemberWithdrawnEvent 발행 (감사 로그)
6. 응답: "회원 탈퇴가 완료되었습니다."
```

- [ ] `member/controller/MemberController.withdraw()`

```java
@PostMapping("/me/withdraw")
public ResponseEntity<ApiResponse<WithdrawResponse>> withdraw(
        @AuthenticationPrincipal Long userId,
        @Valid @RequestBody WithdrawRequest request) {
    return ResponseEntity.ok(ApiResponse.success(memberService.withdraw(userId, request)));
}
```

**주의사항:**
- POST 메서드 사용 (DELETE 아님)
- 탈퇴 후 모든 세션 즉시 폐기
- 개인정보 파기는 파기 배치에서 별도 처리

**완료 기준:** 탈퇴 → status=WITHDRAWN 확인, 이후 로그인 → AUTH_003 확인

---

## Step 3-10. Refresh Token Redis 관리 유틸 (공통 추출)

- [ ] `auth/service/RefreshTokenService.java` (또는 AuthService 내부 private 메서드)

여러 곳에서 반복되는 Redis 작업을 메서드로 추출:

| 메서드 | 설명 |
|--------|------|
| `saveRefreshToken(jti, userId, expiresAt)` | `refresh:{jti}` SET + `user_sessions:{userId}` SADD |
| `deleteRefreshToken(jti, userId)` | `refresh:{jti}` DEL + `user_sessions:{userId}` SREM |
| `revokeAllSessions(userId)` | Set 순회 → 개별 DEL → Set DEL, 폐기 수 반환 |
| `existsRefreshToken(jti)` | `refresh:{jti}` EXISTS |

**완료 기준:** 로그인/로그아웃/재발급/비밀번호 변경/탈퇴 모두 이 메서드 사용

---

## Phase 3 최종 체크리스트

- [ ] 회원가입 → 201, DB 저장, 중복 → 409
- [ ] 로그인 → 토큰 발급, 상태별 에러 (LOCKED/WITHDRAWN/SUSPENDED)
- [ ] 토큰 재발급 → Rotation 정상, 재사용 감지 → 전체 세션 폐기
- [ ] 로그아웃 → 204, refresh token 폐기
- [ ] 전체 로그아웃 → 모든 세션 폐기, 카운트 반환
- [ ] 내 정보 조회 → 마스킹 적용
- [ ] 닉네임 수정 → 중복 확인 + 반영
- [ ] 개인정보 수정 → 부분 업데이트 + 암호화 저장
- [ ] 비밀번호 변경 → 전체 세션 폐기 + 재로그인 필요
- [ ] 회원 탈퇴 → WITHDRAWN + 세션 폐기 + 이후 로그인 불가
