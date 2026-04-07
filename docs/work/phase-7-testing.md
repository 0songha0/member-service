# Phase 7: 테스트

> 목표: 단위 테스트, 통합 테스트, E2E 인증 흐름 테스트 작성
> 선행 조건: Phase 4, 5 완료

---

## Step 7-1. 테스트 인프라 설정

### 7-1-a. TestContainers 설정

- [ ] `src/test/resources/application-test.yml`

```yaml
spring:
  datasource:
    # TestContainers가 동적으로 설정
  jpa:
    hibernate:
      ddl-auto: validate
  flyway:
    enabled: true
  data:
    redis:
      # TestContainers가 동적으로 설정

jwt:
  secret: test-jwt-secret-key-must-be-at-least-256-bits-long-for-hs256-algorithm
  access-token-expiry: 900
  refresh-token-expiry: 604800

encryption:
  key: test-encryption-key-32bytes!!

member:
  withdrawal-retention-days: 30
  dormant-threshold-days: 365
  lock-duration-minutes: 30

rate-limit:
  login: 10
  signup: 5
  general: 60
```

- [ ] `src/test/java/.../IntegrationTestBase.java`

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers
public abstract class IntegrationTestBase {

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
        .withDatabaseName("membership")
        .withUsername("test")
        .withPassword("test");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine")
        .withExposedPorts(6379);

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired
    protected MockMvc mockMvc;

    // 또는 TestRestTemplate / WebTestClient
}
```

---

## Step 7-2. 단위 테스트 — Service/Util

### 7-2-a. JwtProvider 테스트

- [ ] `common/security/JwtProviderTest.java`

```
테스트 항목:
- Access Token 생성 → claims 정상 (sub, role, type, exp)
- Refresh Token 생성 → claims 정상 (sub, jti, type, exp)
- 유효한 토큰 검증 → true
- 만료된 토큰 검증 → false (또는 ExpiredJwtException)
- 변조된 토큰 검증 → false
- type claim 추출 → "access" / "refresh"
```

### 7-2-b. MaskingUtil 테스트

- [ ] `common/encryption/MaskingUtilTest.java`

```
테스트 항목:
- maskName("홍길동") → "홍**"
- maskName("홍") → 최소 마스킹 규칙
- maskName(null) → null
- maskPhone("01012345678") → "010-****-5678"
- maskEmail("hongildong@example.com") → "ho***@example.com"
- maskEmail("a@x.com") → 2자 이하 로컬파트 처리
- maskBirthDate("1990-01-15") → "1990-**-**"
```

### 7-2-c. AesEncryptConverter 테스트

- [ ] `common/encryption/AesEncryptConverterTest.java`

```
테스트 항목:
- 암호화 → 복호화 → 원본 동일
- null 입력 → null 반환
- 같은 평문을 두 번 암호화 → 서로 다른 암호문 (IV 랜덤)
- 잘못된 암호문 복호화 → 예외
```

### 7-2-d. AuthService 테스트

- [ ] `auth/service/AuthServiceTest.java` (Mockito)

```
Mock 대상: MemberRepository, JwtProvider, LoginAttemptService, RedisTemplate

테스트 항목:
- 로그인 성공 → 토큰 반환
- 이메일 없음 → AUTH_001
- 비밀번호 불일치 → AUTH_001, failCount 증가
- LOCKED 상태 → AUTH_002
- LOCKED + locked_until 경과 → 자동 해제 후 로그인 성공
- WITHDRAWN → AUTH_003
- SUSPENDED → AUTH_004
- DORMANT → ACTIVE 자동 전환 후 성공
- 5회 초과 실패 → LOCKED 전환
- 토큰 재발급 정상 → Rotation 동작
- 토큰 재사용 감지 → 전체 세션 폐기 + AUTH_007
```

### 7-2-e. MemberService 테스트

- [ ] `member/service/MemberServiceTest.java` (Mockito)

```
Mock 대상: MemberRepository, MemberPrivacyRepository, PasswordEncoder, EventPublisher

테스트 항목:
- 회원가입 성공
- 이메일 중복 → MEMBER_001
- 닉네임 중복 → MEMBER_002
- 전화번호 중복 → MEMBER_010
- 닉네임 수정 성공
- 닉네임 수정 중복 → MEMBER_002
- 비밀번호 변경 성공 → 세션 폐기 + 이벤트 발행
- 현재 비밀번호 불일치 → MEMBER_008
- 새 비밀번호 동일 → MEMBER_004
- 탈퇴 성공 → WITHDRAWN + 세션 폐기 + 이벤트 발행
- 탈퇴 비밀번호 불일치 → MEMBER_008
```

### 7-2-f. 동시 가입 데이터 정합성 테스트

- [ ] `member/service/ConcurrentSignupTest.java` (SpringBootTest)

```
테스트 항목:
- 동일 이메일 동시 가입 (10 스레드) → 1명만 성공, 9명 MEMBER_001
- 동일 전화번호 동시 가입 (10 스레드) → 1명만 성공, 9명 MEMBER_010
- 동일 닉네임 동시 가입 (10 스레드) → 1명만 성공, 9명 MEMBER_002
- 대량 동시 가입 (100 스레드, 각각 다른 정보) → 전부 성공, TPS 측정

검증 사항:
- DB UNIQUE 제약 조건 동작 확인
- Race Condition 없이 정확히 1명만 성공
- 데이터베이스 최종 레코드 수 검증
- 트랜잭션 격리 수준 검증
```

**기술 구현:**
```java
ExecutorService + CountDownLatch로 동시 실행
AtomicInteger로 성공/실패 카운트
각 스레드는 try-catch로 예외 처리
최종 DB count() 검증
```

### 7-2-g. AdminMemberService 테스트

- [ ] `member/service/AdminMemberServiceTest.java` (Mockito)

```
테스트 항목:
- 상태 변경: ACTIVE → SUSPENDED 성공
- 상태 변경: SUSPENDED → ACTIVE 성공
- 상태 변경: LOCKED → ACTIVE 성공 (locked_until null 확인)
- 상태 변경: ACTIVE → LOCKED 실패 (비허용 전이, MEMBER_006)
- 상태 변경: WITHDRAWN 회원 → MEMBER_007
- 없는 회원 → MEMBER_005
- 민감정보 조회 → 이벤트 발행 확인
```

### 7-2-h. LoginAttemptService 테스트

- [ ] `auth/service/LoginAttemptServiceTest.java`

```
Mock 대상: RedisTemplate

테스트 항목:
- increaseFailCount → Redis INCR 호출
- getFailCount → 정상 반환
- isBlocked → 5회 초과 시 true
- resetFailCount → Redis DEL 호출
```

---

## Step 7-3. 통합 테스트 — Controller + Security + DB

### 7-3-a. Auth API 통합 테스트

- [ ] `auth/controller/AuthControllerIntegrationTest.java` (extends IntegrationTestBase)

```
테스트 항목:
- POST /auth/signup → 201, DB 저장 확인
- POST /auth/signup 중복 이메일 → 409
- POST /auth/signup 유효성 실패 → 400
- POST /auth/login → 200, 토큰 반환 + login_history(SUCCESS) 생성
- POST /auth/login 잘못된 비밀번호 → 401 + login_history(FAIL_PASSWORD) 생성
- POST /auth/reissue → 200, 새 토큰 반환
- POST /auth/reissue 재사용된 토큰 → 401 (AUTH_007)
- POST /auth/reissue 동시 요청 → 한 요청만 성공, 나머지는 실패 (세션 유지)
- POST /auth/logout (인증 필요) → 204
- POST /auth/logout 토큰 없이 → 401
- POST /auth/logout-all → 200
```

### 7-3-b. Member API 통합 테스트

- [ ] `member/controller/MemberControllerIntegrationTest.java`

```
테스트 항목:
- GET /members/me → 200, 마스킹 확인
- GET /members/me 인증 없이 → 401
- PATCH /members/me → 200, 닉네임 변경
- PATCH /members/me/privacy → 200, 부분 업데이트
- PUT /members/me/password → 200, 세션 폐기
- POST /members/me/withdraw → 200, 이후 로그인 → 401
- GET /members/me/login-history → 200, 페이지네이션
```

### 7-3-c. Admin API 통합 테스트

- [ ] `member/controller/AdminMemberControllerIntegrationTest.java`

```
테스트 항목:
- GET /admin/members → 200, 페이지네이션
- GET /admin/members?status=ACTIVE → 필터 동작
- GET /admin/members/{memberId} → 200, 마스킹
- GET /admin/members/{memberId} 없는 회원 → 404
- GET /admin/members/{memberId}/sensitive → 200, 원본 + audit_log 생성
- PATCH /admin/members/{memberId}/status → 200
- PATCH /admin/members/{memberId}/status 비허용 전이 → 400
- GET /admin/members/{memberId}/audit-logs → 200
- USER 역할로 /admin/** 접근 → 403
```

---

## Step 7-4. E2E 인증/인가 흐름 테스트

- [ ] `e2e/AuthFlowE2ETest.java` (extends IntegrationTestBase)

### 시나리오 1: 전체 라이프사이클

```
1. 회원가입 (POST /auth/signup) → 201
2. 로그인 (POST /auth/login) → 토큰 발급
3. 내 정보 조회 (GET /members/me) → 200
4. 토큰 재발급 (POST /auth/reissue) → 새 토큰
5. 이전 refresh token으로 재발급 시도 → AUTH_007 (재사용 감지)
6. 재로그인 필요
```

### 시나리오 2: 로그인 실패 → 계정 잠금 → 자동 해제

```
1. 회원가입
2. 잘못된 비밀번호로 5회 로그인 시도 → AUTH_001
3. 6회째 시도 → AUTH_002 (LOCKED)
4. 30분 경과 시뮬레이션 (locked_until 조작)
5. 정상 비밀번호로 로그인 → 성공 (자동 해제)
```

### 시나리오 3: Admin 회원 관리

```
1. ADMIN 계정으로 로그인
2. 회원 목록 조회 → 마스킹 확인
3. 특정 회원 민감정보 조회 → 원본 + audit_log 확인
4. 회원 상태 SUSPENDED로 변경
5. 해당 회원 로그인 시도 → AUTH_004
6. 상태 ACTIVE로 복구
7. 해당 회원 로그인 → 성공
```

### 시나리오 4: 비밀번호 변경 → 전체 세션 폐기

```
1. 로그인 (디바이스 A) → tokenA
2. 로그인 (디바이스 B) → tokenB
3. 디바이스 A에서 비밀번호 변경
4. 디바이스 B의 refresh token으로 reissue → 실패
5. 새 비밀번호로 재로그인 → 성공
```

### 시나리오 5: 회원 탈퇴

```
1. 회원가입 + 로그인
2. 탈퇴 (POST /members/me/withdraw)
3. 이후 로그인 시도 → AUTH_003
4. 감사 로그 확인
```

---

## Step 7-5. Rate Limiting 테스트

- [ ] `common/ratelimit/RateLimitTest.java`

```
테스트 항목:
- 로그인 API 10회 호출 → 정상
- 11회째 → 429 (COMMON_004)
- 1분 후 → 다시 정상
- 다른 IP → 별도 카운팅
```

---

## Step 7-6. 성능/부하 테스트 (k6)

### 7-6-a. k6 스크립트 작성

**목적:**
- 회원가입 API의 대량 동시 요청 처리 능력 검증
- Rate Limit 동작 확인
- 응답 시간 측정 (p95, p99)
- 실패율 측정

**구현 파일:**

- [x] `loadtest/signup-smoke-test.js`
  ```javascript
  // 스모크 테스트: 기본 동작 확인
  // 5 VUs, 30초 실행
  // Threshold: p(95) < 1초, 실패율 < 1%
  ```

- [x] `loadtest/signup-load-test.js`
  ```javascript
  // 부하 테스트: 점진적 부하 증가
  // Stage 1: 0 → 10 VUs (30초)
  // Stage 2: 10 VUs 유지 (1분)
  // Stage 3: 10 → 20 VUs (30초)
  // Stage 4: 20 VUs 유지 (1분)
  // Stage 5: 20 → 0 VUs (30초)
  // Threshold: p(95) < 500ms, 실패율 < 10%
  ```

- [x] `loadtest/README.md`
  - k6 설치 방법 (brew, Docker)
  - 실행 명령어
  - 결과 해석 가이드
  - Rate Limit 고려사항

**테스트 데이터 생성 전략:**
```javascript
function generateUniqueUser() {
  const timestamp = Date.now();
  const random = Math.random().toString(36).substring(7);
  const vuId = __VU;  // Virtual User ID
  const iterId = __ITER;  // Iteration number

  return {
    email: `user${vuId}_${iterId}_${random}@test.com`,
    password: 'Password1!',
    nickname: `user${vuId}${iterId}${random}`,
    name: '테스트유저',
    phone: `010${timestamp.toString().slice(-8)}`,
    birthDate: '1990-01-15'
  };
}
```

### 7-6-b. 테스트 환경 설정

- [x] `src/main/resources/application-loadtest.yml`
  ```yaml
  # 부하 테스트 전용 프로파일
  rate-limit:
    login: 1000
    signup: 1000
    general: 10000

  spring:
    datasource:
      hikari:
        maximum-pool-size: 50  # 동시 연결 처리를 위해 증가
  ```

**실행 방법:**
```bash
# 1. loadtest 프로파일로 애플리케이션 실행
./gradlew bootRun --args='--spring.profiles.active=loadtest'

# 2. k6 스모크 테스트 실행
k6 run loadtest/signup-smoke-test.js

# 또는 Docker 사용 (k6 설치 불필요)
docker run --rm -i --add-host=host.docker.internal:host-gateway \
  grafana/k6 run -e BASE_URL=http://host.docker.internal:8080 \
  - < loadtest/signup-smoke-test.js
```

### 7-6-c. 검증 항목

**성능 지표:**
- [ ] http_req_duration p(95) < 500ms
- [ ] http_req_duration p(99) < 1초
- [ ] http_req_failed < 10%
- [ ] 동시 사용자 20명 처리 가능

**비즈니스 검증:**
- [ ] status is 201
- [ ] response has userId
- [ ] response success field is true

**Rate Limit 검증:**
- [ ] IP 기반 5회/분 제한 동작 확인 (일반 환경)
- [ ] 제한 초과 시 429 응답
- [ ] 1분 후 자동 복구 확인

### 7-6-d. 결과 기록

**기대 산출물:**
- 테스트 실행 결과 스크린샷
- 주요 메트릭 정리 (TPS, 응답 시간, 실패율)
- 병목 지점 분석 (있다면)
- 개선 권장 사항

**문서화:**
- `docs/performance-test.md`에 실제 측정 결과 기록
- README에서 성능 테스트 섹션 링크

### 7-6-e. k6 선택 이유

- [x] `docs/DECISIONS.md`에 기술 의사결정 기록
  - k6 vs JMeter vs Gatling 비교
  - Git 친화적 (JavaScript 스크립트)
  - Docker 기반 실행 (로컬 설치 불필요)
  - CI/CD 통합 용이
  - 프로젝트 규모에 적합

---

## Phase 7 최종 체크리스트

- [ ] JwtProvider 단위 테스트 통과
- [ ] MaskingUtil 단위 테스트 통과
- [ ] AesEncryptConverter 단위 테스트 통과
- [ ] AuthService 단위 테스트 통과 (모든 로그인 시나리오)
- [ ] MemberService 단위 테스트 통과
- [ ] AdminMemberService 단위 테스트 통과
- [ ] Auth API 통합 테스트 통과
- [ ] Member API 통합 테스트 통과
- [ ] Admin API 통합 테스트 통과
- [ ] E2E 인증 흐름 5개 시나리오 통과
- [ ] Rate Limiting 테스트 통과
- [ ] 전체 `./gradlew test` 통과
- [x] k6 스모크 테스트 스크립트 작성
- [x] k6 부하 테스트 스크립트 작성
- [x] loadtest 프로파일 설정 (Rate Limit 완화)
- [x] k6 스모크 테스트 실행 및 결과 기록
- [ ] k6 부하 테스트 실행 (선택)
- [x] 성능 테스트 도구 선택 이유 문서화 (DECISIONS.md)
- [x] 성능 테스트 결과 문서화 (performance-test.md)
