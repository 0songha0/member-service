# 기술 의사결정 기록

프로젝트 구현 중 내린 기술적 결정과 그 이유를 기록한다.

---

## 트래픽 급증 대응: 100 TPS → 5,000 TPS

### 요구사항

**평시와 급증 시 트래픽 차이:**
- 평시: 100 TPS 수준의 안정적인 가입 요청
- 이벤트/프로모션: 1~3분 내 5,000 TPS 이상으로 급증
- 동일 이메일/전화번호로 동시 가입 시도 시 데이터 무결성 보장 필요

### 아키텍처 결정

#### 1. Connection Pool (HikariCP)

**현재 구현:**
- Spring Boot 기본값 사용 (maximum-pool-size: 10)
- 별도 HikariCP 설정 없음

**고민했던 점:**
- 5,000 TPS 급증 시 커넥션 풀 크기가 충분한가?
- 커넥션 수를 늘려야 하는가?

**결론:**
- 현재는 기본값으로 충분
- 실제 ConcurrentSignupTest (100개 스레드)도 통과

**실제 병목은 커넥션 풀이 아님:**
- DB INSERT 속도 (인덱스 유지 비용)
- BCrypt 해싱 (약 100ms)
- 네트워크 I/O

#### 2. 동시 가입 요청 데이터 무결성

**문제:**
```
동일 이메일로 10개 스레드가 동시 가입 시도
→ save() 사용 시 DB에 여러 건 저장될 위험
→ 트랜잭션 커밋 시점에서야 UNIQUE 제약 위반 발생
```

**해결: saveAndFlush + 예외 처리**
```java
try {
    memberRepository.saveAndFlush(member);
    // 즉시 SQL 실행 → UNIQUE 제약 위반 즉시 감지
} catch (DataIntegrityViolationException e) {
    String message = e.getMessage().toUpperCase();
    if (message.contains("EMAIL")) {
        throw new BusinessException(ErrorCode.MEMBER_001);
    } else if (message.contains("PHONE")) {
        throw new BusinessException(ErrorCode.MEMBER_010);
    }
}
```

**DB 레벨 방어:**
```sql
-- 이메일 UNIQUE 제약
CONSTRAINT uk_member_email UNIQUE (email)

-- 전화번호 해시 UNIQUE 제약 (암호화된 필드는 UNIQUE 불가)
CONSTRAINT uk_member_privacy_phone_hash UNIQUE (phone_hash)
```

**검증:**
- `ConcurrentSignupTest`: 10개 스레드 동시 가입 → 1건만 성공, 9건 중복 에러
- 100개 스레드 동시 가입 테스트 통과

#### 3. Rate Limiting (보안과 성능의 균형)

**현재 설정:**
```yaml
rate-limit:
  signup: 5   # IP당 1분에 5회 (= 0.083 TPS)
  login: 10   # IP당 1분에 10회 (= 0.166 TPS)
  general: 60 # 유저당 1분에 60회 (= 1 TPS)
```

**5,000 TPS 요구사항과의 관계:**

현재 Rate Limit (5회/분 = 0.083 TPS)과 요구사항(5,000 TPS)의 차이는 의도적 설계:

1. **보안 우선 정책**
   - DDoS, 자동화된 대량 가입 시도 방어
   - 정상 사용자는 1분에 5회 가입 시도 안 함

2. **Rate Limit은 보안 정책이지 성능 한계 아님**
   - DB unique constraints로 동시성 제어
   - Redis 분산 처리
   - Connection Pool, 인덱싱, 캐싱 적용
   - 설정 파일 변경만으로 즉시 완화 가능

3. **이벤트 시 대응 방안**
   - 설정 변경 (`signup: 300000` = 5,000 TPS)
   - 외부 방어층(CloudFlare, AWS WAF) 추가 후 내부 제한 완화
   - IP 기반에서 계정 기반으로 전환

**Redis 기반 구현:**
```java
String key = "rate:" + scope + ":" + identifier;
Long currentCount = redisTemplate.opsForValue().increment(key);
if (currentCount == 1) {
    redisTemplate.expire(key, Duration.ofMinutes(1)); // 1분 윈도우
}
if (currentCount > limit) {
    throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS);
}
```

**아키텍처 검증:**

| 계층 | 역할 | 5,000 TPS 대응 가능 여부 |
|------|------|------------------------|
| **Rate Limit** | DDoS 차단 | 설정 조정 필요 (현재 0.083 TPS) |
| **DB Unique Constraints** | 최종 무결성 보장 | 가능 (동시 요청 처리) |
| **Redis** | 분산 세션, 캐시 | 가능 (Cluster 구성 시 확장) |
| **Connection Pool** | DB 연결 관리 | 가능 (설정 조정으로 확장) |
| **인덱싱** | 조회 성능 | 가능 (B-Tree 인덱스로 O(log N)) |

**윈도우 1분으로 설정한 이유:**
- 짧은 윈도우로 빠른 복구 (1분 후 다시 시도 가능)
- 정상 사용자는 1분에 5회면 충분
- Burst 공격 방어에 효과적
- 분산 환경에서도 정확한 카운팅 (Redis Atomic 연산)

#### 4. Redis 캐싱 (제한적 적용)

**현재 캐시 적용 범위:**
- 관리자의 회원 상세 조회 시에만 캐시 사용
- 일반 사용자의 "내 정보 조회"는 DB 직접 조회

**캐시 구조:**
```redis
member:{memberId} → {"nickname":"user01","role":"USER","status":"ACTIVE"}
TTL: 10분
```

**왜 제한적으로 적용했나:**
- 일반 사용자는 본인 정보만 조회 (조회 빈도 낮음)
- 관리자는 여러 회원 반복 조회 (캐시 효과 큼)
- 과도한 캐싱은 메모리 낭비 + 일관성 문제

**캐시하지 않는 데이터:**
- 개인정보 (name, phone, birth_date)
- 민감정보 유출 위험 최소화

#### 5. DB 인덱스 최적화

**가입 시 필수 조회:**
```sql
-- 이메일 중복 체크 (초당 5,000회)
SELECT id FROM member WHERE email = ?
→ uk_member_email UNIQUE INDEX

-- 전화번호 중복 체크
SELECT member_id FROM member_privacy WHERE phone_hash = ?
→ uk_member_privacy_phone_hash UNIQUE INDEX

-- 닉네임 중복 체크
SELECT id FROM member WHERE nickname = ?
→ uk_member_nickname UNIQUE INDEX
```

**인덱스 없으면:**
- Full Table Scan → 회원 100만 명 시 초당 5,000번 전체 스캔
- DB CPU 100% → 시스템 마비

**인덱스 있으면:**
- B-Tree Index → O(log N) 조회
- 100만 건 → 약 20번 비교로 검색 완료

### 보안 처리

#### 컬럼별 암호화/해시 전략

**1. AES-256-GCM 양방향 암호화 (복호화 필요)**
```java
// member_privacy 테이블
@Convert(converter = AesEncryptConverter.class)
@Column(name = "name_encrypted")
private String name;

@Convert(converter = AesEncryptConverter.class)
@Column(name = "phone_encrypted")
private String phone;

@Convert(converter = AesEncryptConverter.class)
@Column(name = "birth_date_encrypted")
private String birthDate;
```

**적용 컬럼:**
- `member_privacy.name_encrypted` - 이름
- `member_privacy.phone_encrypted` - 전화번호
- `member_privacy.birth_date_encrypted` - 생년월일

**선택 이유:**
- 고객센터에서 원본 조회 필요 (양방향 암호화)
- NIST FIPS 197 표준
- GCM 모드: 암호화 + 무결성 검증 (AEAD)

**2. SHA-256 단방향 해시 (중복 체크)**
```java
// PhoneHashUtil
public static String hash(String phone) {
    return DigestUtils.sha256Hex(normalizePhone(phone));
}
```

**적용 컬럼:**
- `member_privacy.phone_hash` - 전화번호 중복 체크용

**선택 이유:**
- 암호화된 `phone_encrypted`는 UNIQUE 제약 불가
- SHA-256 해시로 중복 검증
- 단방향이라 원본 복구 불가 (보안)

**3. BCrypt 단방향 해시 (Cost Factor 10)**
```java
// SecurityConfig
@Bean
public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(); // 기본 strength 10
}

// 사용
passwordEncoder.encode(password);
```

**적용 컬럼:**
- `member.password_hash` - 비밀번호

**Cost Factor 10 선택 이유:**
- 약 100ms 소요 (brute-force 방어)
- 너무 높으면 (12+): 로그인 UX 저하
- 너무 낮으면 (8-): 공격에 취약
- OWASP 권장 범위

**4. 평문 저장 (암호화 안 함)**

**적용 컬럼:**
- `member.email` - 이메일

**평문 저장 이유:**
- 로그인 시 `WHERE email = ?` 인덱스 필수
- 암호화하면 인덱스 사용 불가
- GDPR Article 4(5): 이메일은 "가명정보"

**5. 응답 마스킹 (전송 시)**
```java
MaskingUtil.maskEmail("user@example.com")  → "us***@example.com"
MaskingUtil.maskPhone("01012345678")       → "010-****-5678"
MaskingUtil.maskName("홍길동")              → "홍**"
MaskingUtil.maskBirthDate("1990-01-15")    → "1990-**-**"
```

**적용:**
- API 응답 DTO (MemberProfileResponse, AdminMemberDetailResponse 등)
- DB는 암호화, 전송은 마스킹

### 동시성 검증

**ConcurrentSignupTest 구현:**
- 10개 스레드 동시 가입 (동일 이메일) - 1건만 성공, 나머지 중복 에러 검증
- 100개 스레드 동시 가입 (각자 다른 정보) - 전체 성공 검증
- 데이터 정합성: DB에 저장된 건수 = 성공 건수 검증

**테스트 목적:**
- saveAndFlush + UNIQUE 제약이 동시성 환경에서도 작동하는지 확인
- 데이터 무결성 보장 여부 검증

**주요 병목:**
- BCrypt 해싱: 약 100ms (회원가입은 빈도 낮아 허용)
- AES 암호화: 1ms 미만 (무시 가능)
- DB INSERT: 인덱스 유지 비용

### 추가 고려사항

**5,000 TPS 이상 확장 전략:**
1. 애플리케이션 서버 Scale-Out (로드밸런서)
2. HikariCP 커넥션 풀 크기 증가 (기본 10 → 30~50)
3. DB Read Replica 추가 (중복 체크 부하 분산)
4. 비동기 가입 처리 (메시지 큐) - 실시간 응답 필요 시 부적합

**현재 구현:**
- Spring Boot 기본 HikariCP 설정 사용
- Redis Rate Limiting으로 과부하 방지
- DB UNIQUE 인덱스로 빠른 중복 체크
- saveAndFlush로 데이터 정합성 보장

## 테이블 설계

### member와 member_privacy 분리

**분리 기준:**
- `member`: 인증/상태 관리에 필요한 정보
- `member_privacy`: 개인정보보호법상 민감정보

**이메일을 암호화하지 않은 이유:**
- 로그인 시 `WHERE email = ?` 인덱스 조회 필수
- 암호화하면 인덱스 사용 불가 → 풀스캔
- GDPR Article 4(5): 이메일은 "가명정보"로 분류
- 대부분의 서비스가 이메일은 평문 저장

**이름/전화번호를 암호화한 이유:**
- 개인정보보호법 제24조: 고유식별정보에 준하는 민감정보
- 고객센터 지원을 위해 복호화 가능한 양방향 암호화 필요
- 조회 빈도가 낮아 성능 영향 적음

**비밀번호를 member에 넣은 이유:**
- BCrypt는 단방향 해시라 복호화 불가능
- 해시값 자체는 평문이 아니므로 분리 불필요
- 인증 과정에서 항상 조회되므로 같은 테이블에 배치

```
member: id, email, password_hash, nickname, role, status
member_privacy: member_id, name_encrypted, phone_encrypted, phone_hash, birth_date_encrypted
```

### audit_log와 login_history 분리

**분리한 이유:**

**1. 데이터 특성 차이**
- `audit_log`: 관리자의 민감 작업 추적 (상태 변경, 개인정보 조회)
- `login_history`: 모든 사용자의 로그인 시도 기록
- 용도가 다르므로 테이블 분리

**2. 데이터량 차이**
- 로그인 시도: 하루 10,000건
- 감사 작업: 하루 50건
- 한 테이블에 합치면 99%가 로그인 기록

**3. 보존 기간 차이**
- `audit_log`: 법적 요구사항으로 3~5년 보관
- `login_history`: 90일~1년 후 파기

**4. 조회 패턴 차이**
- `audit_log`: 특정 작업 유형별 감사
- `login_history`: 개인별 로그인 이력 조회

### FK를 두지 않은 이유 (audit_log, login_history)

**논리 참조만 사용:**
```sql
-- FK 없이 논리적으로만 참조
audit_log.actor_id → member.id
audit_log.target_member_id → member.id
login_history.member_id → member.id
```

**이유:**
- 회원 탈퇴 후 개인정보 파기해도 로그는 보존해야 함
- FK가 있으면 물리 삭제 시 로그도 함께 삭제됨
- 감사 추적성 유지를 위해 로그는 영구 보존

---

## JWT 인증

### Access Token 15분, Refresh Token 7일

**Access Token 15분:**
- OWASP 권장: 15~30분
- 탈취 시 피해 최소화
- 짧아도 Refresh Token으로 재발급하므로 UX 문제 없음

**Refresh Token 7일:**
- 너무 짧으면: 사용자가 자주 재로그인 (UX 저하)
- 너무 길면: 탈취 시 장기간 악용 가능
- 7일: 주말 포함 1주일 사용 가능, 보안과 편의성 균형

### Refresh Token을 Redis에 저장

**DB 대신 Redis를 선택한 이유:**

**1. 성능**
- 토큰 재발급은 초당 수백 건 발생 가능
- Redis는 메모리 DB라 DB보다 10배 이상 빠름

**2. TTL 자동 만료**
```redis
SET refresh:{jti} {metadata} EX 604800  # 7일 후 자동 삭제
```
- DB는 배치로 만료 토큰 삭제 필요
- Redis는 TTL로 자동 정리

**3. 분산 환경 대응**
- 서버 N대가 같은 Redis 공유
- 토큰 재사용 감지 가능

### Refresh Token Rotation (재사용 감지)

**동작 방식:**
```
1. Refresh Token으로 재발급 요청
2. 새 Access Token + 새 Refresh Token 발급
3. 기존 Refresh Token은 Redis에서 삭제
4. 만약 삭제된 토큰으로 재요청 → 탈취 의심 → 전체 세션 폐기
```

**이유:**
- OAuth 2.0 BCP (RFC 8252) 권장
- 토큰 탈취 후 공격자와 정상 사용자가 동시 사용 시 탐지 가능

### JWT 저장 위치 (프론트엔드)

**현재 구현:**
- **Access Token**: 응답 본문 (JSON) → 클라이언트가 저장 (LocalStorage/Memory)
- **Refresh Token**: httpOnly Cookie + Secure

**왜 이 방식을 선택했나:**

**Access Token을 응답 본문으로:**
- 프론트엔드가 자유롭게 관리 가능 (LocalStorage, Memory 등)
- Authorization 헤더로 전송 (`Authorization: Bearer {token}`)
- 15분 짧은 만료로 탈취 위험 최소화
- 모바일 앱 호환성 (Cookie 제한 있음)

**Refresh Token을 httpOnly Cookie로:**
- JavaScript 접근 불가 (XSS 방어)
- 7일 장기 토큰이라 보안 중요
- 브라우저가 자동 전송 (재발급 편의성)
- Secure 속성으로 HTTPS에서만 전송

**트레이드오프:**
- Access Token은 LocalStorage 시 XSS 취약 → 짧은 만료로 보완
- Refresh Token은 Cookie라 CSRF 위험 → SameSite=Strict로 보완

---

## 관리자 권한 관리

### 관리자는 role 변경으로 생성

**별도 관리자 회원가입 API를 만들지 않은 이유:**

**현재 구현:**
```
1. 초기 슈퍼 관리자: 일반 회원가입 후 DB에서 직접 UPDATE
   UPDATE member SET role = 'ADMIN' WHERE email = 'admin@example.com';

2. 추가 관리자: 기존 관리자가 role 변경 API 사용
   POST /api/admin/members/{memberId}/role
   { "role": "ADMIN", "reason": "CS팀 승인 완료" }
```

**초기 관리자를 Flyway로 만들지 않은 이유:**
- 개발/테스트 환경마다 관리자 계정이 다를 수 있음
- 비밀번호를 마이그레이션에 하드코딩하기 어려움
- 운영 환경에서는 보안상 수동 생성이 더 안전

**이 방식의 장점:**

**1. 보안**
- `/admin/signup` 같은 엔드포인트 노출 불필요
- 권한 상승 공격 경로 차단
- 관리자 생성 권한을 기존 관리자만 보유

**2. 감사 추적**
- 누가(actorId), 누구를(memberId), 언제, 왜(reason) 관리자로 만들었는지 기록
- audit_log에 ROLE_CHANGED 이벤트 자동 저장
- 관리자 회원가입 API는 감사 추적이 어려움

**3. 일반적인 패턴**
- 관리자 전용 회원가입 API는 권한 상승 공격 위험
- 기존 회원에게 권한 부여하는 방식이 더 안전
- 초대(invite) 시스템도 본질은 유사: 가입 후 권한 부여

**4. 자기 자신 변경 차단**
- 관리자가 자기 role을 변경하려 하면 거부 (line 214)
- 최소 2명 이상의 관리자 협력 필요

**권한 상승 프로세스:**
```
USER 회원가입 → 슈퍼 관리자 승인 → role 변경 → ADMIN 권한 획득
```

---

## 개인정보 파기 정책

### 법적 근거

**개인정보보호법 제21조(개인정보의 파기)**
> 개인정보처리자는 보유기간의 경과, 개인정보의 처리 목적 달성 등 그 개인정보가 불필요하게 되었을 때에는 지체 없이 그 개인정보를 파기하여야 한다.

### 현재 구현

**1. 회원 탈퇴 처리 (즉시)**
```java
// MemberService.withdraw()
member.setStatus(MemberStatus.WITHDRAWN);      // 상태 변경
member.setWithdrawnAt(LocalDateTime.now());     // 탈퇴 시각 기록
sessionManagementService.revokeAllSessions();   // 전체 세션 폐기
eventPublisher.publishEvent(MemberWithdrawnEvent); // 감사 로그
```

**2. 보존 기간 설정**
```yaml
# application.yml
member:
  withdrawal-retention-days: 30  # 탈퇴 후 30일 보존
```

**3. 개인정보 파기 API (관리자 수동 실행)**
```
POST /api/v1/admin/members/cleanup-withdrawn
{
  "retentionDays": 30  // 선택적, 기본값 30일
}
```

**처리 내용:**
- `member_privacy` 테이블 레코드 삭제 (이름, 전화번호, 생년월일)
- `member` 테이블 정보 익명화:
  ```java
  email = "deleted_{id}@deleted.local"
  nickname = "탈퇴회원_{id}"
  passwordHash = "DELETED"
  status = WITHDRAWN (유지)
  ```

**4. 감사 추적 유지**
- member 행은 삭제하지 않고 익명화
- audit_log, login_history에서 member_id 논리 참조 유지
- FK 없이 논리 참조하므로 파기 후에도 로그 보존

### 설계 결정

**Q: 왜 스케줄러가 아니라 수동 API인가?**

**A: 우선순위와 검증 용이성**
- 관리자가 필요시 수동 실행
- 테스트와 검증이 쉬움

**Q: 왜 member 행을 삭제하지 않는가?**

**A: 감사 추적 보존**
- audit_log에 FK가 없어 물리 삭제 시에도 로그는 남지만, member_id 참조가 끊김
- 익명화된 member 행을 유지하여 "누가 탈퇴했는지" 추적 가능
- 재가입 방지, 통계 목적

**Q: 30일 보존 기간은 왜?**

**A: 법적 보호 기간 + 사용자 보호**
- 실수로 탈퇴한 경우 복구 가능 기간
- 일반적인 산업 관행 (14~30일)
- 정보통신망법 제29조 권고 사항

### 파기 절차

```
1. 회원 탈퇴 요청
   └─> status = WITHDRAWN, withdrawnAt 기록

2. 30일 보존 (서비스 이용 불가)
   └─> 로그인 시 AUTH_003 에러

3. 관리자 파기 API 실행
   └─> member_privacy 삭제
   └─> member 익명화
   └─> 캐시 무효화

4. 감사 로그 영구 보존
   └─> audit_log, login_history 유지
```

---

## 성능 테스트 도구 선택

### k6 선택 이유

**요구사항:**
- 대량 회원가입 성능 테스트
- 동시성 부하 테스트
- 측정 가능한 성능 지표 (TPS, 응답 시간, 실패율)
- 버전 관리 및 코드 리뷰 가능
- CI/CD 통합 가능

**검토한 도구:**

| 도구 | 장점 | 단점 | 결정 |
|------|------|------|------|
| **k6** | - JavaScript 기반, Git 관리 용이<br>- Docker 이미지 제공 (로컬 설치 불필요)<br>- CLI 실행으로 CI/CD 통합 쉬움<br>- 간단한 시나리오 작성 | - GUI 없음 (CLI 전용) | ✅ 선택 |
| JMeter | - 전통적인 부하테스트 도구<br>- GUI 제공 | - XML 설정 파일 (Git diff 어려움)<br>- Java 설치 필요<br>- 현재 프로젝트 규모에서는 설정 비용이 큼 | ❌ |
| Gatling | - Scala 기반, 강력한 시나리오<br>- 리포트 품질 우수 | - Scala/SBT 학습 곡선<br>- 설정 복잡도 높음 | ❌ |
| autocannon | - Node.js 기반, 간단함 | - 시나리오 작성 기능 부족<br>- 엔터프라이즈 수준 기능 부족 | ❌ |

**최종 선택: k6**

**선택 근거:**

1. **Git 친화적**
   - JavaScript 스크립트 파일로 관리
   - PR 리뷰 시 코드 diff 명확
   - 테스트 시나리오 버전 관리 용이

2. **Docker 기반 실행**
   ```bash
   docker run --rm -i grafana/k6 run - < script.js
   ```
   - 로컬 설치 불필요
   - 일관된 실행 환경
   - CI/CD 파이프라인 통합 용이

3. **간결한 시나리오 작성**
   ```javascript
   export const options = {
     stages: [
       { duration: '30s', target: 10 },   // ramp-up
       { duration: '1m', target: 20 },    // sustained
       { duration: '30s', target: 0 },    // ramp-down
     ],
   };
   ```

4. **명확한 성능 메트릭**
   - http_req_duration: p(95), p(99) 백분위수
   - http_req_failed: 실패율
   - checks: 비즈니스 검증 (status 201, response body 구조 등)

5. **도입 방식**
   - 별도 런타임 의존성 없이 실행 가능
   - 테스트 스크립트와 결과 해석을 저장소 안에서 함께 관리 가능
   - 온디맨드 실행 방식으로 운영 환경과 분리 가능

**구현 위치:**
- `loadtest/signup-smoke-test.js`: 기본 동작 확인 (5 VUs, 30초)
- `loadtest/signup-load-test.js`: 점진적 부하 (10 → 20 VUs)
- `loadtest/README.md`: 실행 방법 및 해석 가이드

**Rate Limit 대응:**
- 테스트 전용 프로파일 `application-loadtest.yml` 추가
- rate-limit.signup: 5 → 1000 (1분당)
- 실제 부하를 주지 않고는 검증이 어려운 구간을 분리해서 확인

**Docker Compose 미포함 이유:**
- k6는 애플리케이션 런타임 의존성이 아님
- 필요 시에만 실행하는 도구
- docker-compose.yml에 포함 시 불필요한 서비스 기동
- 대신 `docker run` 명령으로 온디맨드 실행
