# Phase 2: 인증/보안 모듈

> 목표: JWT 토큰 생성/검증, Security Filter Chain, 개인정보 암호화/마스킹, 로그인 시도 관리 구현
> 선행 조건: Phase 1 완료 (엔티티, DB 스키마, 공통 모듈)

---

## Step 2-0. Permission Enum + MemberRole 수정

### 2-0-a. Permission Enum 정의

- [ ] `member/domain/enums/Permission.java`

```java
public enum Permission {
    // 회원 관리
    MEMBER_READ,              // 회원 목록/상세 조회
    MEMBER_WRITE,             // 회원 정보 수정
    MEMBER_DELETE,            // 회원 삭제 (탈퇴 처리)
    MEMBER_SENSITIVE_READ,    // 민감정보 원본 조회 (복호화)
    MEMBER_STATUS_CHANGE,     // 회원 상태 변경
    MEMBER_ROLE_CHANGE,       // 역할 변경 (USER ↔ ADMIN)
    MEMBER_SESSION_MANAGE,    // 세션 조회, 강제 로그아웃

    // 감사 로그
    AUDIT_LOG_READ            // 감사 로그 조회
}
```

**용도:**
- Admin API에서 세분화된 권한 체크
- `@PreAuthorize("hasAuthority('MEMBER_SENSITIVE_READ')")`

---

### 2-0-b. MemberRole에 permissions 추가

- [ ] `member/domain/enums/MemberRole.java` 수정

```java
public enum MemberRole {
    USER(Set.of()),  // 권한 없음 (본인 정보만)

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

    public Set<Permission> getPermissions() {
        return permissions;
    }

    public boolean hasPermission(Permission permission) {
        return permissions.contains(permission);
    }
}
```

**주의사항:**
- USER 역할은 권한 없음 (본인 정보만 접근)
- ADMIN 역할은 모든 권한 보유
- 미래에 MANAGER 역할 추가 시 일부 권한만 부여 가능

**완료 기준:** Permission enum 정의 완료, MemberRole.getPermissions() 호출 가능

---

## Step 2-1. JwtProvider

- [ ] `common/security/JwtProvider.java`

### 설정 주입

```java
@Component
public class JwtProvider {
    @Value("${jwt.secret}") private String secret;
    @Value("${jwt.access-token-expiry}") private long accessTokenExpiry;   // 초 단위
    @Value("${jwt.refresh-token-expiry}") private long refreshTokenExpiry; // 초 단위
    private SecretKey signingKey;

    @PostConstruct
    void init() {
        signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }
}
```

### 메서드 목록

| 메서드 | 입력 | 출력 | 설명 |
|--------|------|------|------|
| `createAccessToken(userId, role)` | Long, MemberRole | String | Access Token 생성 |
| `createRefreshToken(userId)` | Long | String | Refresh Token 생성 (jti=UUID) |
| `validateToken(token)` | String | boolean | 서명 + 만료 검증 |
| `getUserId(token)` | String | Long | sub claim 추출 |
| `getRole(token)` | String | MemberRole | role claim 추출 |
| `getTokenType(token)` | String | String | type claim 추출 ("access" / "refresh") |
| `getJti(token)` | String | String | jti claim 추출 (refresh only) |
| `getExpiration(token)` | String | Date | exp claim 추출 |

### Access Token Claims

```
sub: userId (String으로 변환)
role: "USER" / "ADMIN"
type: "access"
iat: 발급 시각
exp: 발급 시각 + 900초
```

### Refresh Token Claims

```
sub: userId
jti: UUID.randomUUID().toString()
type: "refresh"
iat: 발급 시각
exp: 발급 시각 + 604800초
```

**주의사항:**
- Claims에 email, name 등 개인정보 포함 금지
- 만료된 토큰에서도 claims를 읽을 수 있도록 `parseClaimsJws` 예외 처리 주의 (reissue에서 필요할 수 있음)
- ExpiredJwtException, MalformedJwtException 등 구분 처리

**완료 기준:** 단위 테스트로 토큰 생성 → 검증 → claims 추출 확인

---

## Step 2-2. JwtAuthenticationFilter

- [ ] `common/security/JwtAuthenticationFilter.java`

```java
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtProvider jwtProvider;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                     HttpServletResponse response,
                                     FilterChain filterChain) throws ServletException, IOException {

        // 1. Authorization 헤더에서 토큰 추출
        String token = extractToken(request);

        // 2. 토큰이 없으면 → 다음 필터로 pass (permitAll 경로 허용)
        if (token == null) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            // 3. 토큰 검증
            if (!jwtProvider.validateToken(token)) {
                filterChain.doFilter(request, response);  // 실패 시 Security에서 401 처리
                return;
            }

            // 4. type claim이 "access"인지 확인 (refresh token 차단)
            String tokenType = jwtProvider.getTokenType(token);
            if (!"access".equals(tokenType)) {
                filterChain.doFilter(request, response);
                return;
            }

            // 5. userId, role 추출
            Long userId = jwtProvider.getUserId(token);
            String role = jwtProvider.getRole(token);

            // 6. Authorities 생성 (Role + Permissions)
            List<GrantedAuthority> authorities = new ArrayList<>();

            // 6-1. Role을 Authority로 추가
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role));

            // 6-2. Role의 Permissions를 Authority로 추가
            MemberRole memberRole = MemberRole.valueOf(role);
            memberRole.getPermissions().forEach(permission ->
                authorities.add(new SimpleGrantedAuthority(permission.name()))
            );

            // 예: ADMIN이면
            // authorities = [
            //   "ROLE_ADMIN",
            //   "MEMBER_READ",
            //   "MEMBER_WRITE",
            //   "MEMBER_SENSITIVE_READ",
            //   ...
            // ]

            // 7. Authentication 객체 생성
            UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                    userId,      // principal
                    null,        // credentials
                    authorities  // role + permissions
                );

            // 8. SecurityContext에 설정
            SecurityContextHolder.getContext().setAuthentication(authentication);

        } catch (Exception e) {
            // 예외 발생 시 로깅만 하고 다음 필터로 (AuthEntryPoint에서 처리)
            logger.error("JWT authentication failed", e);
        }

        // 9. 다음 필터로
        filterChain.doFilter(request, response);
    }

    private String extractToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
```

**주의사항:**
- `/auth/signup`, `/auth/login`, `/auth/reissue` 경로는 Security permitAll이므로, 필터에서 토큰이 없어도 통과시켜야 함
- 필터에서 직접 에러 응답을 반환하지 않고, Security의 AuthEntryPoint에서 처리
- **principal에 userId (Long) 저장** → Controller에서 `@AuthenticationPrincipal Long userId`로 추출
- **authorities에 "ROLE_" prefix 필수** → `hasRole("ADMIN")`이 작동하려면 "ROLE_ADMIN" 필요
- **authorities에 Permission도 추가** → `hasAuthority("MEMBER_READ")`를 위해 Permission.name()도 포함
- MemberRole enum의 getPermissions() 메서드 필요 (Step 2-0에서 추가)

---

## Step 2-3. SecurityConfig

- [ ] `common/config/SecurityConfig.java`

```java
@Configuration
@EnableWebSecurity
@EnableMethodSecurity  // @PreAuthorize 활성화
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                            JwtAuthenticationFilter jwtFilter,
                                            CustomAuthEntryPoint entryPoint,
                                            CustomAccessDeniedHandler deniedHandler) {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(STATELESS))
            .authorizeHttpRequests(auth -> auth
                // permitAll — 개별 엔드포인트 명시 (일괄 /auth/** 금지)
                .requestMatchers(POST, "/api/v1/auth/signup").permitAll()
                .requestMatchers(POST, "/api/v1/auth/login").permitAll()
                .requestMatchers(POST, "/api/v1/auth/reissue").permitAll()
                // Swagger
                .requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll()
                // Admin
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                // 나머지 인증 필요
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(entryPoint)     // 401
                .accessDeniedHandler(deniedHandler)        // 403
            )
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
```

**핵심 주의사항:**
- `/auth/**` 일괄 permitAll 절대 금지 → logout, logout-all은 인증 필요
- reissue는 access token 없이 호출되므로 permitAll
- ADMIN 경로는 `hasRole("ADMIN")` — Filter에서 "ROLE_ADMIN" authority로 설정

---

## Step 2-4. CustomAuthEntryPoint + AccessDeniedHandler

- [ ] `common/security/CustomAuthEntryPoint.java`

```
implements AuthenticationEntryPoint
- 401 응답: ApiResponse.error("COMMON_002", "인증이 필요합니다")
- Content-Type: application/json; charset=UTF-8
```

- [ ] `common/security/CustomAccessDeniedHandler.java`

```
implements AccessDeniedHandler
- 403 응답: ApiResponse.error("COMMON_003", "접근 권한이 없습니다")
```

**주의사항:**
- ObjectMapper로 JSON 직렬화 후 response body에 직접 write
- charset=UTF-8 명시 (한글 메시지 깨짐 방지)

**완료 기준:** 토큰 없이 인증 필요 API 호출 → `COMMON_002` 응답, USER로 admin API 호출 → `COMMON_003` 응답

---

## Step 2-5. AesEncryptConverter

- [ ] `common/encryption/AesEncryptConverter.java`

```java
@Converter
public class AesEncryptConverter implements AttributeConverter<String, String> {

    // @Value 사용 불가 (JPA Converter는 Spring Bean이 아닐 수 있음)
    // → ApplicationContext에서 가져오거나, static holder 패턴 사용
    // 또는 @Component + @Converter(autoApply = false) 조합

    public String convertToDatabaseColumn(String attribute) {
        // AES-256 암호화 → Base64 인코딩
    }

    public String convertToEntityAttribute(String dbData) {
        // Base64 디코딩 → AES-256 복호화
    }
}
```

### 구현 세부사항

- 알고리즘: `AES/GCM/NoPadding` (AES-256-GCM)
- 키: 환경변수 `ENCRYPTION_KEY`에서 32바이트 키 추출
- IV: 암호화 시마다 12바이트 랜덤 생성
- 저장 형식: `Base64(IV + ciphertext + authTag)`
- 복호화 시: Base64 디코딩 → IV(12바이트) 분리 → 복호화
- null 입력 → null 반환

**주의사항:**
- GCM 모드는 IV 재사용 금지 — 매번 새로운 IV 생성 필수
- Phase 1에서 placeholder로 만들었다면 이 시점에 실제 구현으로 교체

**완료 기준:** MemberPrivacy 저장 → DB에 암호화된 값 확인 → 조회 시 복호화된 평문 반환

---

## Step 2-6. MaskingUtil

- [ ] `common/encryption/MaskingUtil.java`

```java
public final class MaskingUtil {

    public static String maskName(String name) {
        // "홍길동" → "홍**"
        // 첫 글자 외 마스킹
    }

    public static String maskPhone(String phone) {
        // "01012345678" → "010-****-5678"
        // 중간 4자리 마스킹
    }

    public static String maskEmail(String email) {
        // "hongildong@example.com" → "ho***@example.com"
        // 로컬파트 앞 2자 외 마스킹
    }

    public static String maskBirthDate(String birthDate) {
        // "1990-01-15" → "1990-**-**"
        // 연도만 노출
    }
}
```

**엣지 케이스:**
- null 입력 → null 반환
- 이름 1글자 → `*` 로 반환? → 최소 마스킹 적용 정의 필요
- 이메일 로컬파트 2자 이하 → 전체 마스킹 (예: `a@x.com` → `*@x.com`)

**완료 기준:** 각 마스킹 메서드에 대한 단위 테스트 통과

---

## Step 2-7. LoginAttemptService

- [ ] `auth/service/LoginAttemptService.java`

### Redis Key

```
login_attempt:{normalizedEmail}
```

- 값: 정수 (실패 횟수)
- TTL: 30분 (첫 실패 시 설정)

### 메서드

| 메서드 | 설명 |
|--------|------|
| `increaseFailCount(email)` | 실패 횟수 +1, 첫 실패 시 TTL 30분 설정 |
| `getFailCount(email)` | 현재 실패 횟수 반환 (키 없으면 0) |
| `isBlocked(email)` | 실패 횟수 > 5 여부 |
| `resetFailCount(email)` | 키 삭제 (로그인 성공 시) |

### 연동 흐름 (Phase 3 로그인에서 사용)

```
1. 로그인 요청 수신
2. 이메일 정규화 (trim + toLowerCase)
3. DB에서 회원 조회
4. 회원 status 확인 (LOCKED이면 locked_until 체크)
5. LoginAttemptService.getFailCount() → 5 초과이면
   → member.status = LOCKED, locked_until = NOW() + 30분 → DB 저장
   → AUTH_002 반환
6. 비밀번호 검증
   - 실패 → increaseFailCount() → AUTH_001 반환
   - 성공 → resetFailCount() → 토큰 발급
```

**주의사항:**
- `@Value("${member.lock-duration-minutes}")` 로 잠금 기간 주입
- 이메일은 반드시 정규화된 값으로 Redis 키 생성

**완료 기준:** Redis에 실패 횟수 증가/초기화/TTL 정상 동작 확인

---

## Phase 2 최종 체크리스트

- [ ] JwtProvider 토큰 생성/검증 동작
- [ ] JwtAuthenticationFilter가 SecurityFilterChain에 정상 등록
- [ ] permitAll 경로 (signup, login, reissue)는 토큰 없이 접근 가능
- [ ] 인증 필요 경로는 토큰 없으면 401 (`COMMON_002`)
- [ ] ADMIN 경로는 USER 토큰으로 접근 시 403 (`COMMON_003`)
- [ ] AesEncryptConverter 암복호화 정상 동작
- [ ] MaskingUtil 모든 마스킹 규칙 단위 테스트 통과
- [ ] LoginAttemptService Redis 연동 정상
