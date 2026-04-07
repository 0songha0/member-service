# 테이블 명세서

## 목적

이 문서는 회원 서비스의 DB 테이블 구조, 컬럼 제약, 인덱스, 운영 규칙을 정리한 기준 문서다.
ERD가 구조를 보여주는 문서라면, 이 문서는 구현과 검증 기준을 제공하는 명세 문서다.

---

## 테이블 목록

| 테이블 | 설명 | 비고 |
|--------|------|------|
| `member` | 회원 핵심 정보 | 인증, 상태, 역할, 비민감 기본 정보 |
| `member_privacy` | 회원 민감 개인정보 | `member` 와 1:1, 암호화 저장 |
| `audit_log` | 민감 작업 감사 이력 | append-only, FK 없음, AFTER_COMMIT 이벤트로 적재 |
| `login_history` | 로그인 시도 이력 | 성공/실패 기록, append-only, FK 없음 |

> Refresh Token, 세션 목록, 로그인 실패 카운트(잠금 판단용), Rate Limit 데이터, 회원 상세 캐시는 DB 테이블이 아니라 Redis에서 관리한다.

---

## 1. `member`

### 테이블 목적

회원의 식별, 인증, 상태, 역할을 저장하는 핵심 테이블이다.

### 컬럼 명세

| 컬럼명 | 타입 | NULL | 기본값 | 제약/인덱스 | 설명 |
|--------|------|------|--------|-------------|------|
| `id` | `BIGINT` | N | AUTO_INCREMENT | PK | 회원 고유 식별자 |
| `email` | `VARCHAR(255)` | N | - | UNIQUE (`uk_member_email`) | 로그인 식별자, 정규화 후 저장 |
| `password_hash` | `VARCHAR(255)` | N | - | - | BCrypt 해시 |
| `nickname` | `VARCHAR(50)` | N | - | UNIQUE (`uk_member_nickname`) | 서비스 표시명 |
| `role` | `VARCHAR(20)` | N | `'USER'` | INDEX (`idx_member_role`) | 회원 역할 |
| `status` | `VARCHAR(20)` | N | `'ACTIVE'` | INDEX (`idx_member_status`) | 회원 상태 |
| `locked_until` | `DATETIME` | Y | `NULL` | - | 자동 잠금 해제 시각 |
| `last_login_at` | `DATETIME` | Y | `NULL` | INDEX (`idx_member_last_login`) | 마지막 로그인 시각 |
| `withdrawn_at` | `DATETIME` | Y | `NULL` | COMPOSITE (`idx_member_withdrawn`) | 탈퇴 처리 시각 |
| `created_at` | `DATETIME` | N | `CURRENT_TIMESTAMP` | INDEX (`idx_member_created_at`) | 생성 시각 |
| `updated_at` | `DATETIME` | N | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | - | 수정 시각 |

### 값 규칙

| 컬럼 | 허용 값/규칙 |
|------|--------------|
| `email` | 소문자 변환 + trim 정규화 후 저장 |
| `password_hash` | 평문 저장 금지, BCrypt 단방향 해시만 저장 |
| `role` | `USER`, `ADMIN` |
| `status` | `ACTIVE`, `DORMANT`, `SUSPENDED`, `LOCKED`, `WITHDRAWN` |
| `locked_until` | `status=LOCKED` 일 때만 의미 있음 |
| `withdrawn_at` | `status=WITHDRAWN` 일 때만 의미 있음 |

### 인덱스

| 인덱스명 | 컬럼 | 유형 | 용도 |
|----------|------|------|------|
| `uk_member_email` | `email` | UNIQUE | 로그인, 이메일 중복 확인 |
| `uk_member_nickname` | `nickname` | UNIQUE | 닉네임 중복 확인 |
| `idx_member_status` | `status` | INDEX | 상태별 필터링 |
| `idx_member_role` | `role` | INDEX | 역할별 필터링 |
| `idx_member_created_at` | `created_at` | INDEX | 가입일 기준 조회 |
| `idx_member_status_created` | `status`, `created_at` | COMPOSITE | 관리자 목록 복합 조건 |
| `idx_member_last_login` | `last_login_at` | INDEX | 휴면 전환 배치 조회 |
| `idx_member_withdrawn` | `status`, `withdrawn_at` | COMPOSITE | 탈퇴 회원 파기 배치 조회 |

### 운영 규칙

- 이메일은 검색성과 UNIQUE 제약 때문에 평문 저장한다.
- 로그인 실패 횟수는 `member` 컬럼으로 두지 않고 Redis에서 관리한다.
- `LOCKED -> ACTIVE` 전환 시 `locked_until`은 `NULL` 로 초기화한다.
- `WITHDRAWN` 상태 전환 시 `withdrawn_at`을 함께 기록한다.
- 탈퇴 후 개인정보 파기 전까지는 닉네임 UNIQUE 제약을 유지한다.

---

## 2. `member_privacy`

### 테이블 목적

회원의 민감 개인정보를 별도 분리하여 암호화 저장하는 테이블이다.

### 컬럼 명세

| 컬럼명 | 타입 | NULL | 기본값 | 제약/인덱스 | 설명 |
|--------|------|------|--------|-------------|------|
| `member_id` | `BIGINT` | N | - | PK, FK -> `member.id` | 회원 ID, 1:1 관계 키 |
| `name_encrypted` | `VARCHAR(512)` | N | - | - | 암호화된 이름 |
| `phone_encrypted` | `VARCHAR(512)` | N | - | - | 암호화된 전화번호 (보관용) |
| `phone_hash` | `VARCHAR(64)` | N | - | UNIQUE (`uk_member_privacy_phone_hash`) | 전화번호 해시 (중복 체크용) |
| `birth_date_encrypted` | `VARCHAR(512)` | Y | `NULL` | - | 암호화된 생년월일 |
| `created_at` | `DATETIME` | N | `CURRENT_TIMESTAMP` | - | 생성 시각 |
| `updated_at` | `DATETIME` | N | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | - | 수정 시각 |

### 값 규칙

| 컬럼 | 허용 값/규칙 |
|------|--------------|
| `member_id` | 반드시 `member.id` 와 1:1 대응 |
| `name_encrypted` | AES-256-GCM 등 양방향 암호화 결과만 저장 |
| `phone_encrypted` | 암호화된 전화번호 원본 (복호화 가능) |
| `phone_hash` | SHA-256(정규화된 전화번호), 중복 방지 및 검색용 |
| `birth_date_encrypted` | 값이 없으면 `NULL` 허용 |

### 인덱스

| 인덱스명 | 컬럼 | 유형 | 용도 |
|----------|------|------|------|
| `uk_member_privacy_phone_hash` | `phone_hash` | UNIQUE | 전화번호 중복 방지 |

### 운영 규칙

- surrogate key 없이 `member_id` 자체를 PK로 사용한다.
- 일반 회원 조회는 가능하면 `member` 테이블만 조회하고, 민감정보가 필요할 때만 `member_privacy`를 조회한다.
- `phone_encrypted`는 암호화된 원본 저장, `phone_hash`는 중복 체크 및 검색용으로 사용한다.
- 전화번호는 정규화(숫자만 추출) 후 SHA-256 해시를 생성하여 `phone_hash`에 저장한다.
- 암호화 컬럼은 검색/정렬 기준으로 사용하지 않으며, 해시 컬럼을 활용한다.
- 애플리케이션 레벨에서 `@MapsId` 또는 동등한 1:1 키 공유 매핑을 사용한다.

---

## 3. `audit_log`

### 테이블 목적

회원 상태 변경, 민감정보 조회, 보안 이벤트를 추적하기 위한 감사 이력 테이블이다.

### 컬럼 명세

| 컬럼명 | 타입 | NULL | 기본값 | 제약/인덱스 | 설명 |
|--------|------|------|--------|-------------|------|
| `id` | `BIGINT` | N | AUTO_INCREMENT | PK | 로그 식별자 |
| `actor_id` | `BIGINT` | N | - | INDEX (`idx_audit_actor`) | 작업 수행자 회원 ID |
| `actor_role` | `VARCHAR(20)` | N | - | - | 작업 수행자 역할 |
| `target_member_id` | `BIGINT` | Y | `NULL` | INDEX (`idx_audit_target`) | 작업 대상 회원 ID |
| `action` | `VARCHAR(50)` | N | - | INDEX (`idx_audit_action`) | 작업 유형 |
| `detail` | `TEXT` | Y | `NULL` | - | JSON 문자열 상세 정보 |
| `ip_address` | `VARCHAR(45)` | N | - | - | 요청 IP 주소 |
| `created_at` | `DATETIME` | N | `CURRENT_TIMESTAMP` | INDEX (`idx_audit_created`) | 기록 시각 |

### action 코드

| action 값 | 의미 | detail 예시 |
|-----------|------|-------------|
| `SENSITIVE_INFO_VIEWED` | 관리자 민감정보 원본 조회 | `{"viewedFields":["name","phone","birthDate"]}` |
| `STATUS_CHANGED` | 회원 상태 변경 | `{"beforeStatus":"ACTIVE","afterStatus":"SUSPENDED","reason":"비정상 활동"}` |
| `PASSWORD_CHANGED` | 비밀번호 변경 | `{"revokedSessionCount":3}` |
| `MEMBER_WITHDRAWN` | 회원 탈퇴 처리 | `{"withdrawnBy":"SELF"}` |
| `TOKEN_REUSE_DETECTED` | Refresh Token 재사용 감지 | `{"revokedSessionCount":3,"detectedJti":"abc-123"}` |

### 인덱스

| 인덱스명 | 컬럼 | 유형 | 용도 |
|----------|------|------|------|
| `idx_audit_actor` | `actor_id` | INDEX | 작업 수행자 기준 조회 |
| `idx_audit_target` | `target_member_id` | INDEX | 작업 대상 회원 기준 조회 |
| `idx_audit_action` | `action` | INDEX | 작업 유형별 조회 |
| `idx_audit_created` | `created_at` | INDEX | 시간 범위 조회 |
| `idx_audit_target_created` | `target_member_id`, `created_at` | COMPOSITE | 특정 회원 이력 시간순 조회 |

### 운영 규칙

- `audit_log` 는 append-only 이다. UPDATE/DELETE 대상이 아니다.
- `actor_role` 은 작업 시점의 역할 스냅샷으로 저장한다.
- `actor_id`, `target_member_id` 에 FK를 두지 않는다.
- 회원이 물리 삭제되더라도 감사 로그는 남아야 하므로 논리적 참조만 유지한다.
- 감사 로그는 비즈니스 로직에서 직접 INSERT하지 않고 Spring의 transaction after-commit 이벤트로 적재한다.
- 배치 작업 로그는 `audit_log` 대신 애플리케이션 운영 로그로 관리한다.

---

## 4. `login_history`

### 테이블 목적

로그인 시도(성공/실패)를 기록하는 테이블이다. 사용자 본인의 로그인 활동 모니터링과 보안 분석에 활용한다.

### 컬럼 명세

| 컬럼명 | 타입 | NULL | 기본값 | 제약/인덱스 | 설명 |
|--------|------|------|--------|-------------|------|
| `id` | `BIGINT` | N | AUTO_INCREMENT | PK | 로그 식별자 |
| `member_id` | `BIGINT` | Y | `NULL` | COMPOSITE (`idx_login_member`) | 회원 ID (실패 시 NULL 가능) |
| `email` | `VARCHAR(255)` | N | - | COMPOSITE (`idx_login_email`) | 시도한 이메일 (정규화된 값) |
| `result` | `VARCHAR(20)` | N | - | COMPOSITE (`idx_login_result`) | 로그인 결과 |
| `ip_address` | `VARCHAR(45)` | N | - | - | 요청 IP 주소 |
| `user_agent` | `VARCHAR(512)` | Y | `NULL` | - | 브라우저/클라이언트 정보 |
| `created_at` | `DATETIME` | N | `CURRENT_TIMESTAMP` | INDEX (`idx_login_created`) | 시도 시각 |

### 값 규칙

| 컬럼 | 허용 값/규칙 |
|------|--------------|
| `member_id` | 로그인 성공 시 회원 ID, 존재하지 않는 이메일로 시도 시 `NULL` |
| `email` | 정규화(소문자 + trim)된 이메일 |
| `result` | `SUCCESS`, `FAIL_PASSWORD`, `FAIL_LOCKED`, `FAIL_SUSPENDED`, `FAIL_WITHDRAWN`, `FAIL_NOT_FOUND` |

### 인덱스

| 인덱스명 | 컬럼 | 유형 | 용도 |
|----------|------|------|------|
| `idx_login_member` | `member_id`, `created_at` | COMPOSITE | 회원별 로그인 이력 조회 |
| `idx_login_email` | `email`, `created_at` | COMPOSITE | 이메일별 시도 분석 |
| `idx_login_result` | `result`, `created_at` | COMPOSITE | 실패 패턴 분석 |
| `idx_login_created` | `created_at` | INDEX | 시간 범위 조회, 보존 기간 관리 |

### 운영 규칙

- `login_history` 는 append-only 이다. UPDATE/DELETE 대상이 아니다.
- `member_id` 에 FK를 두지 않는다. 회원 익명화 후에도 로그인 이력은 보존한다.
- API 응답에서는 로그인 실패 사유를 구분하지 않는다 (AUTH_001 통합). `result` 구분은 내부 보안 분석 전용이다.
- 보존 기간: 운영 정책에 따라 90일~1년 후 파기 (별도 배치).
- audit_log와 역할 분리: audit_log는 관리자 민감 작업 추적, login_history는 인증 시도 기록.

---

## 관계 명세

| 관계 | 카디널리티 | 구현 방식 |
|------|------------|-----------|
| `member` - `member_privacy` | 1:1 | `member_privacy.member_id` 가 PK이자 FK |
| `member` - `audit_log` | 1:N | FK 없이 `actor_id`, `target_member_id` 로 논리 참조 |
| `member` - `login_history` | 1:N | FK 없이 `member_id` 로 논리 참조 (실패 시 NULL 가능) |

---

## Redis 보조 구조

| 구조 | Key 패턴 | Value | TTL | 설명 |
|------|----------|-------|-----|------|
| Refresh Token | `refresh:{jti}` | JSON 메타데이터 | refresh token 만료 시간과 동일 | 토큰 회전 및 재사용 감지용 |
| 세션 목록 | `user_sessions:{memberId}` | Set\<jti\> | refresh token 만료 시간과 동일 | 전체 로그아웃, 비밀번호 변경 시 일괄 폐기용 |
| 로그인 실패 카운트 | `login_attempt:{normalizedEmail}` | 정수 | 30분 | 잠금 판단용 |
| Rate Limit | `rate:{scope}:{identifier}` | 정수 | 정책별 윈도우 | 로그인/회원가입/API 요청 제한 |
| 회원 캐시 | `member:{memberId}` | JSON | 10분 | 비민감 상세 조회 캐시 |

### 회원 캐시 필드

```json
{
  "memberId": 1,
  "nickname": "user01",
  "role": "USER",
  "status": "ACTIVE",
  "createdAt": "2026-04-05T17:30:00"
}
```

- 캐시에는 `email`, `name`, `phone`, `birthDate`를 넣지 않는다.
- 관리자 검색 목록은 DB에서 직접 조회하고, 캐시는 상세 조회의 비민감 데이터만 담당한다.
