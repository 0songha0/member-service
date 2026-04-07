# Phase 1: 기반 인프라

> 목표: 프로젝트 골격 구성, 로컬 개발 환경, 공통 모듈, DB 스키마, JPA 엔티티 완성
> 선행 조건: 없음

---

## Step 1-1. 프로젝트 초기화

- [ ] Spring Boot 3.x + Java 21 + Gradle 프로젝트 생성
- [ ] `build.gradle` 작성 (아래 전체 내용 사용)

**build.gradle (보안 취약점 없는 최신 안정 버전):**

```groovy
plugins {
    id 'java'
    id 'org.springframework.boot' version '3.3.4'
    id 'io.spring.dependency-management' version '1.1.6'
}

group = 'com.membership'
version = '1.0.0'
sourceCompatibility = '21'

configurations {
    compileOnly {
        extendsFrom annotationProcessor
    }
}

repositories {
    mavenCentral()
}

ext {
    queryDslVersion = '5.1.0'
    jjwtVersion = '0.12.6'
    testcontainersVersion = '1.20.1'
}

dependencies {
    // Spring Boot Starters
    implementation 'org.springframework.boot:spring-boot-starter-web'
    implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
    implementation 'org.springframework.boot:spring-boot-starter-security'
    implementation 'org.springframework.boot:spring-boot-starter-validation'
    implementation 'org.springframework.boot:spring-boot-starter-data-redis'

    // JWT
    implementation "io.jsonwebtoken:jjwt-api:${jjwtVersion}"
    runtimeOnly "io.jsonwebtoken:jjwt-impl:${jjwtVersion}"
    runtimeOnly "io.jsonwebtoken:jjwt-jackson:${jjwtVersion}"

    // QueryDSL (Jakarta EE)
    implementation "com.querydsl:querydsl-jpa:${queryDslVersion}:jakarta"
    annotationProcessor "com.querydsl:querydsl-apt:${queryDslVersion}:jakarta"
    annotationProcessor 'jakarta.annotation:jakarta.annotation-api'
    annotationProcessor 'jakarta.persistence:jakarta.persistence-api'

    // Database
    runtimeOnly 'com.mysql:mysql-connector-j'
    implementation 'org.flywaydb:flyway-core'
    implementation 'org.flywaydb:flyway-mysql'

    // API Documentation
    implementation 'org.springdoc:springdoc-openapi-starter-webmvc-ui:2.6.0'

    // Lombok (optional, 권장)
    compileOnly 'org.projectlombok:lombok'
    annotationProcessor 'org.projectlombok:lombok'

    // Test
    testImplementation 'org.springframework.boot:spring-boot-starter-test'
    testImplementation 'org.springframework.security:spring-security-test'
    testImplementation "org.testcontainers:testcontainers:${testcontainersVersion}"
    testImplementation "org.testcontainers:junit-jupiter:${testcontainersVersion}"
    testImplementation "org.testcontainers:mysql:${testcontainersVersion}"
}

tasks.named('test') {
    useJUnitPlatform()
}

// QueryDSL 설정
def querydslDir = "$buildDir/generated/querydsl"

sourceSets {
    main.java.srcDirs += [querydslDir]
}

tasks.withType(JavaCompile) {
    options.annotationProcessorGeneratedSourcesDirectory = file(querydslDir)
}

clean {
    delete file(querydslDir)
}
```

**버전 선정 근거:**
- **Spring Boot 3.3.4**: 2024년 9월 릴리스, 보안 패치 적용, 안정화된 최신 버전
- **jjwt 0.12.6**: CVE 패치 완료, JWT 보안 강화
- **QueryDSL 5.1.0**: Jakarta EE 네임스페이스 지원
- **TestContainers 1.20.1**: Spring Boot 3.3 호환성 보장
- **springdoc-openapi 2.6.0**: Spring Boot 3.3 지원, Swagger UI 보안 업데이트

- [ ] `application.yml` 프로파일 구성 (default, local, test)
- [ ] 패키지 구조 생성 (빈 패키지라도 `.gitkeep` 또는 `package-info.java`)

```
src/main/java/com/membership/
├── common/config/
├── common/security/
├── common/encryption/
├── common/exception/
├── common/model/
├── common/ratelimit/
├── auth/controller/
├── auth/service/
├── auth/domain/entity/
├── auth/domain/repository/
├── auth/domain/enums/
├── auth/dto/
├── member/controller/
├── member/service/
├── member/domain/entity/
├── member/domain/repository/
├── member/domain/enums/
├── member/dto/
├── member/mapper/
├── audit/domain/entity/
├── audit/domain/repository/
├── audit/service/
└── audit/event/
```

- [ ] `settings.gradle` 작성

```groovy
rootProject.name = 'member-service'
```

- [ ] Gradle Wrapper 생성 (Gradle 8.10 사용)

```bash
gradle wrapper --gradle-version 8.10
```

**완료 기준:** `./gradlew build` 성공 (테스트 제외, `-x test` 옵션 사용)

---

## Step 1-2. Docker Compose (MySQL + Redis)

- [ ] `docker-compose.yml` 작성

```yaml
services:
  mysql:
    image: mysql:8.0
    ports: ["3306:3306"]
    environment:
      MYSQL_DATABASE: membership
      MYSQL_ROOT_PASSWORD: root
    volumes:
      - mysql_data:/var/lib/mysql
    command: --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci

  redis:
    image: redis:7-alpine
    ports: ["6379:6379"]

volumes:
  mysql_data:
```

- [ ] `application-local.yml` 작성 (MySQL + Redis 연결 설정)

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/membership?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Seoul
    username: root
    password: root
  jpa:
    hibernate:
      ddl-auto: validate
    properties:
      hibernate:
        format_sql: true
    show-sql: true
  data:
    redis:
      host: localhost
      port: 6379
  flyway:
    enabled: true
    locations: classpath:db/migration

jwt:
  secret: local-dev-jwt-secret-key-must-be-at-least-256-bits-long-for-hs256
  access-token-expiry: 900
  refresh-token-expiry: 604800

encryption:
  key: local-dev-encryption-key-32b!
```

**완료 기준:** `docker compose up -d` 후 MySQL/Redis 접속 확인

---

## Step 1-3. 공통 모듈 — BaseEntity, ApiResponse, 예외 처리

### 1-3-a. BaseEntity

- [ ] `common/model/BaseEntity.java`

```
@MappedSuperclass + @EntityListeners(AuditingEntityListener.class)
- createdAt: LocalDateTime (@CreatedDate)
- updatedAt: LocalDateTime (@LastModifiedDate)
```

- [ ] `common/config/JpaConfig.java` — `@EnableJpaAuditing`

### 1-3-b. ApiResponse

- [ ] `common/model/ApiResponse.java`

```java
public record ApiResponse<T>(
    boolean success,
    T data,
    ErrorDetail error
) {
    public record ErrorDetail(String code, String message) {}

    public static <T> ApiResponse<T> success(T data) { ... }
    public static ApiResponse<?> error(String code, String message) { ... }
}
```

### 1-3-c. 예외 처리

- [ ] `common/exception/ErrorCode.java` (enum)

```
AUTH_001 ~ AUTH_007  (401)
MEMBER_001 ~ MEMBER_008  (400, 404, 409)
COMMON_001 ~ COMMON_005  (400, 401, 403, 429, 500)

각 항목: httpStatus(HttpStatus), code(String), message(String)
```

- [ ] `common/exception/BusinessException.java`

```java
public class BusinessException extends RuntimeException {
    private final ErrorCode errorCode;
}
```

- [ ] `common/exception/GlobalExceptionHandler.java`

```
@RestControllerAdvice
- handleBusinessException → ApiResponse.error(code, message)
- handleMethodArgumentNotValid → COMMON_001
- handleAccessDeniedException → COMMON_003
- handleException → COMMON_005 (fallback)
```

**완료 기준:** 예외를 throw했을 때 일관된 JSON 에러 응답 반환 확인

---

## Step 1-4. Flyway 마이그레이션

- [ ] `src/main/resources/db/migration/V1__create_member_table.sql`

```sql
CREATE TABLE member (
    id              BIGINT       AUTO_INCREMENT PRIMARY KEY,
    email           VARCHAR(255) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    nickname        VARCHAR(50)  NOT NULL,
    role            VARCHAR(20)  NOT NULL DEFAULT 'USER',
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    locked_until    DATETIME     NULL,
    last_login_at   DATETIME     NULL,
    withdrawn_at    DATETIME     NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT uk_member_email    UNIQUE (email),
    CONSTRAINT uk_member_nickname UNIQUE (nickname)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```

- [ ] `V2__create_member_privacy_table.sql`

```sql
CREATE TABLE member_privacy (
    member_id              BIGINT       PRIMARY KEY,
    name_encrypted         VARCHAR(512) NOT NULL,
    phone_encrypted        VARCHAR(512) NOT NULL,
    phone_hash             VARCHAR(64)  NOT NULL,
    birth_date_encrypted   VARCHAR(512) NULL,
    created_at             DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at             DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT fk_privacy_member FOREIGN KEY (member_id) REFERENCES member(id),
    CONSTRAINT uk_member_privacy_phone_hash UNIQUE (phone_hash)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```

- [ ] `V3__create_audit_log_table.sql`

```sql
CREATE TABLE audit_log (
    id                 BIGINT       AUTO_INCREMENT PRIMARY KEY,
    actor_id           BIGINT       NOT NULL,
    actor_role         VARCHAR(20)  NOT NULL,
    target_member_id   BIGINT       NULL,
    action             VARCHAR(50)  NOT NULL,
    detail             TEXT         NULL,
    ip_address         VARCHAR(45)  NOT NULL,
    created_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```

> audit_log.actor_id, target_member_id에 FK 없음 (탈퇴 후 보존)

- [ ] `V4__create_login_history_table.sql`

```sql
CREATE TABLE login_history (
    id              BIGINT       AUTO_INCREMENT PRIMARY KEY,
    member_id       BIGINT       NULL,
    email           VARCHAR(255) NOT NULL,
    result          VARCHAR(20)  NOT NULL,
    ip_address      VARCHAR(45)  NOT NULL,
    user_agent      VARCHAR(512) NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```

> login_history.member_id에 FK 없음 (로그인 실패 시 NULL 가능, 회원 익명화 후 보존)

- [ ] `V5__add_indexes.sql`

```sql
-- member 인덱스
CREATE INDEX idx_member_status          ON member(status);
CREATE INDEX idx_member_role            ON member(role);
CREATE INDEX idx_member_created_at      ON member(created_at);
CREATE INDEX idx_member_status_created  ON member(status, created_at);
CREATE INDEX idx_member_last_login      ON member(last_login_at);
CREATE INDEX idx_member_withdrawn       ON member(status, withdrawn_at);

-- audit_log 인덱스
CREATE INDEX idx_audit_actor           ON audit_log(actor_id);
CREATE INDEX idx_audit_target          ON audit_log(target_member_id);
CREATE INDEX idx_audit_action          ON audit_log(action);
CREATE INDEX idx_audit_created         ON audit_log(created_at);
CREATE INDEX idx_audit_target_created  ON audit_log(target_member_id, created_at);

-- login_history 인덱스
CREATE INDEX idx_login_member          ON login_history(member_id, created_at);
CREATE INDEX idx_login_email           ON login_history(email, created_at);
CREATE INDEX idx_login_result          ON login_history(result, created_at);
CREATE INDEX idx_login_created         ON login_history(created_at);
```

**완료 기준:** 앱 기동 시 Flyway 마이그레이션 성공, MySQL에서 테이블/인덱스 확인

---

## Step 1-5. JPA 엔티티 + Enum + Repository

### 1-5-a. Enum 정의

- [ ] `member/domain/enums/MemberStatus.java`

```java
public enum MemberStatus {
    ACTIVE, DORMANT, SUSPENDED, LOCKED, WITHDRAWN
}
```

- [ ] `member/domain/enums/MemberRole.java`

```java
public enum MemberRole {
    USER, ADMIN
}
```

### 1-5-b. Member 엔티티

- [ ] `member/domain/entity/Member.java`

```
@Entity @Table(name = "member")
extends BaseEntity

필드:
- id (Long, @Id @GeneratedValue)
- email (String)
- passwordHash (String, @Column(name = "password_hash"))
- nickname (String)
- role (MemberRole, @Enumerated(STRING))
- status (MemberStatus, @Enumerated(STRING))
- lockedUntil (LocalDateTime, nullable)
- lastLoginAt (LocalDateTime, nullable)
- withdrawnAt (LocalDateTime, nullable)
- privacy (MemberPrivacy, @OneToOne(mappedBy, cascade, fetch=LAZY))
```

**주의사항:**
- `@Enumerated(EnumType.STRING)` 사용
- `privacy`는 Lazy 로딩, 일반 조회에서 불필요한 JOIN 방지

### 1-5-c. MemberPrivacy 엔티티

- [ ] `member/domain/entity/MemberPrivacy.java`

```
@Entity @Table(name = "member_privacy")
extends BaseEntity

필드:
- memberId (Long, @Id) — surrogate PK 아님, member.id와 동일
- member (Member, @OneToOne @MapsId @JoinColumn(name = "member_id"))
- name (String, @Convert(converter = AesEncryptConverter.class), column = "name_encrypted")
- phone (String, @Convert(converter = AesEncryptConverter.class), column = "phone_encrypted")
- phoneHash (String, @Column(unique = true, length = 64), column = "phone_hash") — SHA-256 해시, 중복 체크용
- birthDate (String, @Convert(converter = AesEncryptConverter.class), column = "birth_date_encrypted")
```

**주의사항:**
- `@MapsId`로 member_id를 PK이자 FK로 사용
- `AesEncryptConverter`는 Phase 2에서 구현. 이 단계에서는 `@Convert` 어노테이션만 달아두고, Converter는 placeholder로 생성

### 1-5-d. AuditLog 엔티티

- [ ] `audit/domain/entity/AuditLog.java`

```
@Entity @Table(name = "audit_log")

필드:
- id (Long, @Id @GeneratedValue)
- actorId (Long, 작업 수행자 회원 ID)
- actorRole (String, 작업 수행자 역할)
- targetMemberId (Long, nullable, 작업 대상 회원 ID)
- action (String)
- detail (String, @Column(columnDefinition = "TEXT"))
- ipAddress (String)
- createdAt (LocalDateTime)
```

**주의사항:**
- BaseEntity 상속하지 않음 (updatedAt 불필요, append-only)
- FK 없음 — `actorId`, `targetMemberId`는 값만 참조
- `createdAt`은 `@Column(updatable = false)`

### 1-5-e. LoginHistory 엔티티

- [ ] `auth/domain/enums/LoginResult.java`

```java
public enum LoginResult {
    SUCCESS, FAIL_PASSWORD, FAIL_LOCKED, FAIL_SUSPENDED, FAIL_WITHDRAWN, FAIL_NOT_FOUND
}
```

- [ ] `auth/domain/entity/LoginHistory.java`

```
@Entity @Table(name = "login_history")

필드:
- id (Long, @Id @GeneratedValue)
- memberId (Long, nullable)
- email (String)
- result (LoginResult, @Enumerated(STRING))
- ipAddress (String)
- userAgent (String, nullable)
- createdAt (LocalDateTime)
```

**주의사항:**
- BaseEntity 상속하지 않음 (updatedAt 불필요, append-only)
- FK 없음 — `memberId`는 값만 참조
- `createdAt`은 `@Column(updatable = false)`

### 1-5-f. Repository 인터페이스

- [ ] `member/domain/repository/MemberRepository.java`

```java
public interface MemberRepository extends JpaRepository<Member, Long> {
    Optional<Member> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByNickname(String nickname);
}
```

- [ ] `member/domain/repository/MemberPrivacyRepository.java`

```java
public interface MemberPrivacyRepository extends JpaRepository<MemberPrivacy, Long> {
}
```

- [ ] `audit/domain/repository/AuditLogRepository.java`

```java
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    Page<AuditLog> findByTargetMemberId(Long targetMemberId, Pageable pageable);
}
```

- [ ] `auth/domain/repository/LoginHistoryRepository.java`

```java
public interface LoginHistoryRepository extends JpaRepository<LoginHistory, Long> {
    Page<LoginHistory> findByMemberIdOrderByCreatedAtDesc(Long memberId, Pageable pageable);
}
```

**완료 기준:** 앱 기동 시 JPA 엔티티 ↔ Flyway 스키마 validate 통과

---

## Step 1-6. Redis 설정

- [ ] `common/config/RedisConfig.java`

```java
@Configuration
public class RedisConfig {
    @Bean
    public RedisTemplate<String, String> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, String> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(new StringRedisSerializer());
        return template;
    }
}
```

**완료 기준:** Redis 연결 확인 (ping/pong)

---

## Step 1-7. application.yml 환경변수 구조화

- [ ] `application.yml` (공통 설정)

```yaml
spring:
  profiles:
    active: local

jwt:
  secret: ${JWT_SECRET}
  access-token-expiry: 900
  refresh-token-expiry: 604800

encryption:
  key: ${ENCRYPTION_KEY}

member:
  withdrawal-retention-days: 30
  dormant-threshold-days: 365
  lock-duration-minutes: 30

rate-limit:
  login: 10
  signup: 5
  general: 60
```

**완료 기준:** `docker compose up -d && ./gradlew bootRun --args='--spring.profiles.active=local'` 정상 기동

---

## Phase 1 최종 체크리스트

- [ ] Gradle 빌드 성공
- [ ] Docker Compose (MySQL + Redis) 정상 기동
- [ ] Flyway 마이그레이션 5개 파일 적용 완료
- [ ] JPA 엔티티 validate 통과 (스키마 불일치 없음)
- [ ] 예외 발생 시 ApiResponse 에러 형식 반환 확인
- [ ] Redis 연결 정상
