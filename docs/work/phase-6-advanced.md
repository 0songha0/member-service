# Phase 6: 부가 기능

> 목표: Rate Limiting, 감사 로그 이벤트 리스너, Redis 캐싱, Swagger 설정
> 선행 조건: Phase 3 완료
> Phase 4와 병렬 진행 가능

---

## Step 6-1. 감사 로그 이벤트 시스템

### 6-1-a. 이벤트 클래스 정의

- [ ] `audit/event/MemberSensitiveInfoViewedEvent.java`

```java
public record MemberSensitiveInfoViewedEvent(
    Long actorId,
    String actorRole,
    Long targetMemberId,
    List<String> viewedFields,      // ["name", "phone", "birthDate"]
    String ipAddress
) {}
```

- [ ] `audit/event/MemberStatusChangedEvent.java`

```java
public record MemberStatusChangedEvent(
    Long actorId,
    String actorRole,
    Long targetMemberId,
    String beforeStatus,
    String afterStatus,
    String reason,
    String ipAddress
) {}
```

- [ ] `audit/event/PasswordChangedEvent.java`

```java
public record PasswordChangedEvent(
    Long actorId,
    String actorRole,
    Long targetMemberId,    // 본인 = actorId
    int revokedSessionCount,
    String ipAddress
) {}
```

- [ ] `audit/event/MemberWithdrawnEvent.java`

```java
public record MemberWithdrawnEvent(
    Long actorId,
    String actorRole,
    Long targetMemberId,    // 본인 = actorId
    String ipAddress
) {}
```

- [ ] `audit/event/TokenReuseDetectedEvent.java`

```java
public record TokenReuseDetectedEvent(
    Long actorId,           // 재사용 시도자 (시스템이 감지하지만 토큰 소유자 ID)
    String actorRole,
    Long targetMemberId,    // 전체 세션 무효화 대상 회원
    String detectedJti,
    int revokedSessionCount,
    String ipAddress
) {}
```

### 6-1-b. 이벤트 발행 (ApplicationEventPublisher)

- [ ] Phase 3, 4에서 만든 서비스에 `ApplicationEventPublisher` 주입

```java
@Service
@RequiredArgsConstructor
public class MemberService {
    private final ApplicationEventPublisher eventPublisher;

    // 비밀번호 변경 시:
    eventPublisher.publishEvent(new PasswordChangedEvent(...));

    // 탈퇴 시:
    eventPublisher.publishEvent(new MemberWithdrawnEvent(...));
}
```

각 이벤트 발행 위치:

| 이벤트 | 발행 위치 |
|--------|-----------|
| MemberSensitiveInfoViewedEvent | `AdminMemberService.getMemberSensitive()` |
| MemberStatusChangedEvent | `AdminMemberService.changeStatus()` |
| PasswordChangedEvent | `MemberService.changePassword()` |
| MemberWithdrawnEvent | `MemberService.withdraw()` |
| TokenReuseDetectedEvent | `AuthService.reissue()` (재사용 감지 시) |

### 6-1-c. 이벤트 리스너 (AuditEventListener)

- [ ] `audit/event/AuditEventListener.java`

```java
@Component
@RequiredArgsConstructor
public class AuditEventListener {

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    @EventListener
    public void handleSensitiveInfoViewed(MemberSensitiveInfoViewedEvent event) {
        AuditLog log = AuditLog.builder()
            .actorId(event.actorId())
            .actorRole(event.actorRole())
            .targetMemberId(event.targetMemberId())
            .action("SENSITIVE_INFO_VIEWED")
            .detail(toJson(Map.of("viewedFields", event.viewedFields())))
            .ipAddress(event.ipAddress())
            .build();
        auditLogRepository.save(log);
    }

    @EventListener
    public void handleStatusChanged(MemberStatusChangedEvent event) { ... }

    @EventListener
    public void handlePasswordChanged(PasswordChangedEvent event) { ... }

    @EventListener
    public void handleMemberWithdrawn(MemberWithdrawnEvent event) { ... }

    @EventListener
    public void handleTokenReuseDetected(TokenReuseDetectedEvent event) { ... }

    private String toJson(Object obj) {
        return objectMapper.writeValueAsString(obj);
    }
}
```

### AuditAction enum (선택)

- [ ] `audit/domain/enums/AuditAction.java`

```java
public enum AuditAction {
    SENSITIVE_INFO_VIEWED,
    STATUS_CHANGED,
    PASSWORD_CHANGED,
    MEMBER_WITHDRAWN,
    TOKEN_REUSE_DETECTED
}
```

### IP 주소 추출 유틸

- [ ] `common/util/IpUtils.java`

```java
public final class IpUtils {
    public static String getClientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (hasText(xForwardedFor)) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
```

**주의사항:**
- 이벤트에 IP 주소를 전달하려면, Controller에서 `HttpServletRequest`를 통해 추출하여 Service로 넘겨야 함
- `@EventListener`는 같은 트랜잭션 내에서 실행됨. 감사 로그 저장 실패가 비즈니스 로직에 영향을 주지 않으려면 `@TransactionalEventListener(phase = AFTER_COMMIT)` 또는 try-catch 고려

**완료 기준:** 민감정보 조회, 상태 변경, 비밀번호 변경, 탈퇴, 토큰 재사용 시 audit_log 테이블에 레코드 생성 확인

---

## Step 6-2. Rate Limiting

### 6-2-a. @RateLimit 어노테이션

- [ ] `common/ratelimit/RateLimit.java`

```java
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {
    String type();          // "login", "signup", "general"
    int limit() default 0;  // 0이면 설정에서 읽음
}
```

### 6-2-b. RateLimitInterceptor

- [ ] `common/ratelimit/RateLimitInterceptor.java`

```java
@Component
@RequiredArgsConstructor
public class RateLimitInterceptor implements HandlerInterceptor {

    private final RedisTemplate<String, String> redisTemplate;

    @Value("${rate-limit.login}") private int loginLimit;
    @Value("${rate-limit.signup}") private int signupLimit;
    @Value("${rate-limit.general}") private int generalLimit;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                              Object handler) throws Exception {

        if (!(handler instanceof HandlerMethod handlerMethod)) return true;

        RateLimit rateLimit = handlerMethod.getMethodAnnotation(RateLimit.class);
        if (rateLimit == null) return true;

        String type = rateLimit.type();
        int limit = resolveLimit(type);
        String identifier = resolveIdentifier(type, request);
        String key = "rate:" + type + ":" + identifier;

        // Redis INCR + EXPIRE (1분)
        Long count = redisTemplate.opsForValue().increment(key);
        if (count == 1) {
            redisTemplate.expire(key, Duration.ofMinutes(1));
        }

        if (count > limit) {
            // 429 응답
            response.setStatus(429);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(
                objectMapper.writeValueAsString(
                    ApiResponse.error("COMMON_004", "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요")));
            return false;
        }

        return true;
    }

    private String resolveIdentifier(String type, HttpServletRequest request) {
        // login, signup → IP 기반
        // general → 인증된 userId 기반 (없으면 IP)
    }
}
```

### 6-2-c. WebMvcConfigurer에 인터셉터 등록

- [ ] `common/config/WebMvcConfig.java`

```java
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final RateLimitInterceptor rateLimitInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rateLimitInterceptor)
                .addPathPatterns("/api/**");
    }
}
```

### 6-2-d. Controller에 어노테이션 적용

- [ ] `AuthController`

```java
@PostMapping("/login")
@RateLimit(type = "login")      // IP당 분당 10회
public ResponseEntity<...> login(...) { ... }

@PostMapping("/signup")
@RateLimit(type = "signup")     // IP당 분당 5회
public ResponseEntity<...> signup(...) { ... }
```

- [ ] 일반 API에 `@RateLimit(type = "general")` 적용 (유저당 분당 60회)

**완료 기준:** 임계값 초과 시 429 반환, TTL 1분 후 초기화, IP/유저 기준 분리 동작

---

## Step 6-3. 회원 정보 캐싱 (Redis Cache Aside)

### 6-3-a. 캐시 대상 정의

```
Key: member:{memberId}
Value: JSON { memberId, nickname, role, status, createdAt }
TTL: 10분
```

- email은 캐시에 포함하지 않음
- 민감정보(name, phone, birthDate)는 캐시 대상에서 완전 제외

### 6-3-b. 캐시 로직 구현

- [ ] `member/service/MemberCacheService.java` (또는 MemberService 내부)

```java
@Service
@RequiredArgsConstructor
public class MemberCacheService {

    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String CACHE_PREFIX = "member:";
    private static final Duration CACHE_TTL = Duration.ofMinutes(10);

    public Optional<MemberCacheData> get(Long memberId) {
        String json = redisTemplate.opsForValue().get(CACHE_PREFIX + memberId);
        if (json == null) return Optional.empty();
        return Optional.of(objectMapper.readValue(json, MemberCacheData.class));
    }

    public void put(Long memberId, MemberCacheData data) {
        String json = objectMapper.writeValueAsString(data);
        redisTemplate.opsForValue().set(CACHE_PREFIX + memberId, json, CACHE_TTL);
    }

    public void evict(Long memberId) {
        redisTemplate.delete(CACHE_PREFIX + memberId);
    }
}
```

### 6-3-c. 캐시 적용 위치

| 작업 | 캐시 동작 |
|------|-----------|
| 회원 조회 (상세) | cache miss → DB 조회 → cache put |
| 닉네임 수정 | DB 수정 후 → cache evict |
| 상태 변경 | DB 수정 후 → cache evict |
| 탈퇴 | cache evict |

### 6-3-d. 캐시 미적용 대상

- 민감정보 조회 API (`/sensitive`) → 절대 캐시 금지
- 내 정보 조회 (`/me`) → 실시간성 우선, 캐시 미적용 또는 매우 짧은 TTL

**완료 기준:** 캐시 hit/miss 동작 확인, 수정 후 캐시 무효화 확인, 민감 API 캐시 미적용 확인

---

## Step 6-4. CORS 설정

- [ ] `common/config/CorsConfig.java`

```java
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    @Value("${cors.allowed-origins:http://localhost:3000}")
    private String[] allowedOrigins;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
```

**주의사항:**
- credentials 사용 시 와일드카드(`*`) origin 금지
- 허용 origin은 `application.yml`로 외부화

---

## Step 6-5. Swagger/OpenAPI 설정

- [ ] `common/config/SwaggerConfig.java`

```java
@Configuration
public class SwaggerConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
            .info(new Info()
                .title("회원 서비스 API")
                .version("v1")
                .description("실서비스 수준의 회원 관리 API"))
            .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
            .components(new Components()
                .addSecuritySchemes("bearerAuth",
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")));
    }
}
```

- [ ] SecurityConfig에 Swagger 경로 permitAll 확인

```java
.requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll()
```

- [ ] Controller 메서드에 `@Operation`, `@ApiResponse` 어노테이션 추가 (선택)

**완료 기준:** `/swagger-ui.html` 접근 → API 문서 렌더링, 인증 토큰 입력 후 API 호출 가능

---

## Phase 5 최종 체크리스트

- [ ] 감사 이벤트 5종 발행 + 리스너 저장 동작 확인
- [ ] audit_log에 actorId, actorRole, action, detail(JSON), ipAddress 정상 저장
- [ ] Rate Limiting — login(IP/분당10), signup(IP/분당5), general(유저/분당60)
- [ ] Rate Limit 초과 → 429 + COMMON_004 응답
- [ ] 회원 캐시 — hit/miss/evict 정상 동작
- [ ] 민감정보 API 캐시 미적용
- [ ] CORS 설정 정상
- [ ] Swagger UI 접근 가능
