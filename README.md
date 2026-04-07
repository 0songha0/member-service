# Member Service

Spring Boot 기반 회원 관리 API입니다.  
회원가입, 로그인, 토큰 재발급, 내 정보 관리, 관리자 회원 조회, 감사 로그 조회까지 포함한 단일 서비스 형태로 구성되어 있습니다.

## 주요 기능

- JWT 기반 인증
  - Access Token 15분
  - Refresh Token 7일
- 회원 기능
  - 회원가입
  - 로그인, 로그아웃, 전체 로그아웃
  - 내 정보 조회
  - 닉네임 변경
  - 개인정보 변경
  - 비밀번호 변경
  - 회원 탈퇴
  - 로그인 이력 조회
- 관리자 기능
  - 회원 목록 조회
  - 회원 상세 조회
  - 민감정보 원본 조회
  - 회원 상태 변경
  - 감사 로그 조회
- 운영 관리 기능
  - 역할 변경 (USER ↔ ADMIN)
  - 강제 로그아웃 (전체 세션 종료)
  - 계정 잠금 해제 (LOCKED → ACTIVE)
  - 감사 로그 검색 (action, actorId, memberId, IP, 기간 필터)
- 보안/운영 기능
  - AES 기반 개인정보 암호화
  - BCrypt 비밀번호 해시
  - 권한 기반 접근 제어
  - 감사 로그 적재
  - Redis 기반 세션 관리
  - 동시 가입 요청 처리 (데이터 무결성 보장)
  - Rate limiting
  - Swagger/OpenAPI 문서

## 기술 스택

- Java 21
- Spring Boot 3.3.4
- Spring Security
- Spring Data JPA
- QueryDSL
- Flyway
- MySQL 8
- Redis 7
- Gradle 8.10
- JUnit 5

## 프로젝트 구조

```text
src/main/java/com/membership
├── auth
│   ├── controller
│   ├── domain
│   ├── dto
│   └── service
├── audit
│   ├── domain
│   ├── dto
│   ├── event
│   └── service
├── common
│   ├── config
│   ├── encryption
│   ├── exception
│   ├── model
│   ├── ratelimit
│   └── security
└── member
    ├── controller
    ├── domain
    ├── dto
    └── service
```

## 인증과 토큰

토큰 정책은 다음과 같습니다.

- Access Token
  - 저장 위치: 클라이언트 측
  - 전송 방식: `Authorization: Bearer {token}`
  - 유효시간: 15분
- Refresh Token
  - 저장 위치: `HttpOnly Cookie`
  - 서버 저장: Redis
  - 유효시간: 7일

Redis 키 구조는 다음과 같습니다.

- `refresh:{jti}`
  - refresh token 메타데이터 저장
- `user_sessions:{memberId}`
  - 회원별 활성 세션 jti 집합
- `login_attempt:{normalizedEmail}`
  - 로그인 실패 카운트
- `rate:{scope}:{identifier}`
  - rate limit 카운터
- `member:{memberId}`
  - 비민감 회원 캐시

## 데이터 저장 원칙

- `member`
  - 이메일, 닉네임, 역할, 상태, 로그인 시각 등 비민감 데이터 저장
- `member_privacy`
  - 이름, 전화번호, 생년월일 저장
  - 애플리케이션 레벨에서 암복호화 처리
- `audit_log`
  - 관리자 민감정보 조회, 상태 변경, 비밀번호 변경, 토큰 재사용 감지 등 기록
- `login_history`
  - 로그인 성공/실패 기록

## 로컬 실행

### 1. 사전 준비

필요한 실행 환경:

- Java 21
- Docker Desktop

### 2. MySQL, Redis 실행

프로젝트 루트에서 실행:

```bash
docker compose up -d
```

컨테이너 상태 확인:

```bash
docker ps
```

기본 연결 정보:

- MySQL
  - host: `localhost`
  - port: `3306`
  - database: `membership`
  - username: `root`
  - password: `root`
- Redis
  - host: `localhost`
  - port: `6379`

### 3. 애플리케이션 실행

IntelliJ에서 `MemberServiceApplication.java`를 실행하거나, 터미널에서 아래 명령을 사용합니다.

```bash
./gradlew bootRun
```

기본 프로필은 `local`입니다.

### 4. 확인 포인트

- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

앱 시작 시 Flyway가 자동으로 테이블을 생성합니다.

### 5. Flyway Checksum 오류 해결

마이그레이션 파일 수정 후 실행 시 checksum 불일치 오류가 발생할 수 있습니다.

**해결 방법: DB 초기화**

```bash
# Docker 컨테이너 중지 및 삭제
docker compose down -v

# 다시 시작
docker compose up -d

# 애플리케이션 실행
./gradlew bootRun
```

> `-v` 옵션은 볼륨(데이터)까지 삭제합니다.

## 테스트

전체 테스트:

```bash
./gradlew test
```

컴파일 확인:

```bash
./gradlew compileJava
```

### 테스트 범위

**단위 테스트:**
- JWT 토큰 생성/검증/파싱 (`JwtProviderTest`)
- 마스킹 유틸리티 (`MaskingUtilTest`)
- 회원 서비스 비즈니스 로직 (`MemberServiceTest`)
- 관리자 서비스 비즈니스 로직 (`AdminMemberServiceTest`)
- 감사 이벤트 리스너 (`AuditEventListenerTest`)
- Rate Limit 인터셉터 (`RateLimitInterceptorTest`)

**통합 테스트 (MockMvc):**
- 인증 API (회원가입, 로그인, 토큰 재발급)
- 회원 API (내 정보 조회/수정, 비밀번호 변경)
- 관리자 API (회원 목록, 상세 조회, 상태 변경)

**검증 항목:**
- 정상 케이스와 예외 케이스
- 권한 검증 (USER/ADMIN)
- 입력값 검증 (Validation)
- 비즈니스 규칙 (상태 전이, 자기 자신 역할 변경 방지 등)

**성능 테스트:**
k6를 이용한 부하 테스트. 자세한 내용은 [성능 테스트 결과](docs/performance-test.md) 참조

```bash
# 앱 시작 (loadtest 프로파일)
./gradlew bootRun --args='--spring.profiles.active=loadtest'

# k6 스모크 테스트
docker run --rm -i --add-host=host.docker.internal:host-gateway \
  grafana/k6 run -e BASE_URL=http://host.docker.internal:8080 \
  - < loadtest/signup-smoke-test.js
```

## 빠른 수동 테스트

### 1. 회원가입

`POST /api/v1/auth/signup`

```json
{
  "email": "admin@example.com",
  "password": "Password1!",
  "nickname": "admin01",
  "name": "관리자",
  "phone": "01012345678",
  "birthDate": "1990-01-15"
}
```

### 2. 로그인

`POST /api/v1/auth/login`

```json
{
  "email": "admin@example.com",
  "password": "Password1!"
}
```

응답으로 `accessToken`이 반환되며, `refreshToken`은 쿠키로 설정됩니다.

### 3. 내 정보 조회

`GET /api/v1/members/me`

헤더:

```text
Authorization: Bearer {accessToken}
```

### 4. 관리자 API 테스트

회원가입으로 생성되는 계정은 기본적으로 `USER`입니다.  
관리자 API를 테스트하려면 DB에서 role을 `ADMIN`으로 변경한 뒤 다시 로그인해야 합니다.

예시 SQL:

```sql
UPDATE member SET role = 'ADMIN' WHERE email = 'admin@example.com';
```

그 다음 새로 로그인해서 `role=ADMIN`이 반영된 access token으로 아래 API를 호출합니다.

**기본 관리 기능:**
- `GET /api/v1/admin/members` - 회원 목록 조회 (검색, 필터링, 페이징)
- `GET /api/v1/admin/members/{memberId}` - 회원 상세 조회 (마스킹)
- `GET /api/v1/admin/members/{memberId}/sensitive` - 민감정보 원본 조회
- `PATCH /api/v1/admin/members/{memberId}/status` - 회원 상태 변경

**운영 관리 기능:**
- `PATCH /api/v1/admin/members/{memberId}/role` - 역할 변경
- `POST /api/v1/admin/members/{memberId}/force-logout` - 강제 로그아웃
- `POST /api/v1/admin/members/{memberId}/unlock` - 계정 잠금 해제 (Redis 카운터 초기화 포함)
- `GET /api/v1/admin/members/{memberId}/sessions` - 활성 세션 조회
- `GET /api/v1/admin/audit-logs` - 감사 로그 검색

### 5. 관리자 시나리오 예시

**시나리오 1: 일반 회원을 관리자로 승격**

1. 회원 조회: `GET /api/v1/admin/members?email=user@example.com`
2. 역할 변경: `PATCH /api/v1/admin/members/2/role`
   ```json
   {
     "role": "ADMIN",
     "reason": "CS 담당자 승격"
   }
   ```
3. 감사 로그 확인: `GET /api/v1/admin/audit-logs?action=ROLE_CHANGED&memberId=2`

**시나리오 2: 계정 보안 이슈 대응**

1. 민감정보 조회: `GET /api/v1/admin/members/3/sensitive`
2. 강제 로그아웃: `POST /api/v1/admin/members/3/force-logout`
   ```json
   {
     "reason": "계정 탈취 의심으로 인한 강제 로그아웃"
   }
   ```
3. 회원에게 연락 후 비밀번호 재설정 안내

**시나리오 3: 로그인 실패로 잠긴 계정 해제**

1. 회원 상태 확인: `GET /api/v1/admin/members/4`
2. 본인 확인 후 잠금 해제: `POST /api/v1/admin/members/4/unlock`
   ```json
   {
     "reason": "전화 본인 확인 완료"
   }
   ```

## 에러 코드

| 코드 | HTTP Status | 메시지 |
|------|-------------|--------|
| **인증 (AUTH)** |
| AUTH_001 | 401 | 이메일 또는 비밀번호가 올바르지 않습니다 |
| AUTH_002 | 401 | 계정이 잠겨 있습니다 |
| AUTH_003 | 401 | 탈퇴한 계정입니다 |
| AUTH_004 | 401 | 정지된 계정입니다 |
| AUTH_005 | 401 | Refresh Token이 유효하지 않습니다 |
| AUTH_006 | 401 | Refresh Token이 만료되었습니다 |
| AUTH_007 | 401 | 재사용된 Refresh Token이 감지되었습니다 |
| **회원 (MEMBER)** |
| MEMBER_001 | 409 | 이미 사용 중인 이메일입니다 |
| MEMBER_002 | 409 | 이미 사용 중인 닉네임입니다 |
| MEMBER_003 | 400 | 새 비밀번호 형식이 올바르지 않습니다 |
| MEMBER_004 | 400 | 현재 비밀번호와 동일한 비밀번호로 변경할 수 없습니다 |
| MEMBER_005 | 404 | 회원을 찾을 수 없습니다 |
| MEMBER_006 | 409 | 회원 상태 변경이 불가능합니다 |
| MEMBER_007 | 400 | 탈퇴한 회원의 상태는 변경할 수 없습니다 |
| MEMBER_008 | 400 | 비밀번호가 일치하지 않습니다 |
| MEMBER_009 | 400 | 개인정보가 존재하지 않습니다 |
| MEMBER_010 | 409 | 이미 사용 중인 휴대전화번호입니다 |
| **공통 (COMMON)** |
| COMMON_001 | 400 | 잘못된 요청입니다 |
| COMMON_002 | 401 | 인증이 필요합니다 |
| COMMON_003 | 403 | 접근 권한이 없습니다 |
| COMMON_004 | 429 | 요청 횟수를 초과했습니다 |
| COMMON_005 | 500 | 서버 내부 오류가 발생했습니다 |

## 권한 체계

### 역할 (Role)
- `USER` - 일반 회원
- `ADMIN` - 관리자

### 권한 (Permission)

| 권한 | 설명 | ADMIN |
|------|------|:-----:|
| MEMBER_READ | 회원 조회 | ✓ |
| MEMBER_WRITE | 회원 정보 수정 | ✓ |
| MEMBER_DELETE | 회원 삭제 | ✓ |
| MEMBER_SENSITIVE_READ | 민감정보 원본 조회 | ✓ |
| MEMBER_STATUS_CHANGE | 회원 상태 변경 | ✓ |
| MEMBER_ROLE_CHANGE | 회원 역할 변경 | ✓ |
| MEMBER_SESSION_MANAGE | 세션 관리 (강제 로그아웃) | ✓ |
| AUDIT_LOG_READ | 감사 로그 조회 | ✓ |

USER는 기본 권한 없음. 본인 정보만 접근 가능.

## 성능 및 트래픽 처리

평시 100 TPS, 이벤트 시 5,000 TPS 급증을 처리하기 위한 아키텍처 적용:
- DB UNIQUE 제약으로 동시 가입 요청 무결성 보장
- Redis 분산 처리 (세션, Rate Limit, 캐시)
- Lua Script로 Race Condition 대응

현재 Rate Limit (signup: 5회/분, login: 10회/분)은 보안 우선 정책이며, 이벤트 시 설정 변경으로 완화 가능.

자세한 내용은 [의사결정 기록](docs/DECISIONS.md) 참조.

## 제약 사항

- 공개 회원가입으로는 관리자 계정을 만들 수 없습니다.
- 관리자 권한은 별도 운영 절차로 부여해야 합니다.
- Refresh Token은 Redis와 HttpOnly Cookie를 함께 사용합니다.
- 민감정보 원본 조회와 상태 변경은 감사 로그로 남습니다.
- rate limit은 Redis를 사용하며, Redis 장애 시 차단 우선으로 동작하도록 구성돼 있습니다.

## 문서

### 설계 문서

- [아키텍처 문서](docs/architecture.md) - 전체 시스템 아키텍처, 인증/인가, 보안 설계
- [테이블 명세](docs/table-spec.md) - DB 테이블 스키마, 인덱스, 제약조건
- [ERD 다이어그램](docs/erd.drawio) - 엔티티 관계도
- [API 명세](docs/api-specification.md) - REST API 엔드포인트, 요청/응답 스펙
- [의사결정 기록](docs/DECISIONS.md) - 기술 선택 및 설계 결정 근거
- [성능 테스트 기록](docs/performance-test.md) - 테스트 결과

### 구현 가이드

- [작업 가이드](docs/work/README.md) - Phase별 단계적 구현 가이드 (Phase 1~7)

### AI 협업

- [AI 활용 기록](docs/AI_COLLABORATION.md) - Claude Code 협업 과정

### 참고 자료

- [용어집](docs/glossary.md) - 프로젝트 용어 정의
