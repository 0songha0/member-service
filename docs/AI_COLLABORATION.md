# AI 활용 기록

## 사용 도구

**Claude Code (Claude Opus 4.6)**
Anthropic의 AI 코딩 어시스턴트를 터미널 환경에서 사용했습니다.

---

## 전체 개발 프로세스

### 1단계: 기술 논의 및 스펙 정의

프로젝트 시작 전, Claude와 기술적 요구사항을 논의하면서 스펙을 정의했습니다.

**주요 논의 주제:**

**인증/보안:**
- "JWT vs 세션 방식 중 어떤 게 확장성이 좋을까?"
- "Access Token과 Refresh Token의 적절한 만료 시간은?"
- "Refresh Token Rotation을 어떻게 구현할까?"
- "토큰을 클라이언트에서 어디에 저장해야 하나? (LocalStorage vs Cookie vs Memory)"

**데이터베이스 설계:**
- "개인정보를 별도 테이블로 분리하는 게 맞나?"
- "audit_log와 login_history를 왜 분리해야 하나?"
- "FK를 두지 않는 논리 참조 방식의 장단점은?"
- "암호화된 컬럼에 UNIQUE 제약을 어떻게 거나?"

**암호화 전략:**
- "AES vs RSA vs 단방향 해시, 각각 어떤 경우에 사용?"
- "이메일은 왜 암호화하지 않아도 되나?"
- "BCrypt Cost Factor를 몇으로 설정해야 성능과 보안의 균형이 맞나?"

**트래픽 처리:**
- "평시 100 TPS에서 이벤트 시 급증하는 트래픽을 어떻게 처리?"
- "Connection Pool 크기는 얼마가 적절한가?"
- "동시 가입 요청 시 데이터 무결성을 어떻게 보장?"

이런 논의들을 통해 **기술 스펙을 먼저 확정**했습니다.

### 2단계: 설계 문서 작성 (SDD 방식)

기술 논의를 바탕으로 **Software Design Document** 형식의 설계 문서를 작성했습니다.

**작성한 설계 문서:**

1. **architecture.md** - 시스템 아키텍처
   - 전체 시스템 구성도
   - 인증 플로우, 캐싱 전략, Rate Limiting
   - Event-Driven 감사 로그 아키텍처

2. **table-spec.md** - 데이터베이스 설계
   - 테이블 구조, 컬럼 명세, 인덱스 전략
   - 값 규칙, 운영 규칙
   - Redis 키 구조

3. **api-specification.md** - API 명세
   - 모든 엔드포인트 Request/Response 스펙
   - 에러 코드 정의
   - 인증/권한 규칙

4. **glossary.md** - 용어 정의
   - 도메인 용어 통일
   - 상태값 정의

5. **DECISIONS.md** - 기술 의사결정
   - 트래픽 급증 대응
   - 테이블 설계 근거
   - 암호화/보안 전략
   - JWT 설정 이유
   - 아키텍처 패턴 선택

**설계 문서 작성 방식:**
- Claude가 초안 작성 → 내가 검토 및 수정 → 기술적 근거 추가
- 예: "member_privacy 분리 이유를 GDPR 조항까지 포함해서 써줘"
- 예: "Connection Pool 설정 근거를 MySQL max_connections와 함께 설명해줘"

### 3단계: 작업지시서 작성 (Phase별 Work Guide)

설계 문서를 바탕으로 **실제 구현을 위한 단계별 작업지시서**를 만들었습니다.

**docs/work/ 폴더의 Phase 구조:**

```
Phase 1 (Infrastructure)
  → 프로젝트 초기화, Docker, Flyway, Entity 구조

Phase 2 (Auth & Security)
  → JWT Provider, Security Filter, 암호화 모듈

Phase 3 (Core API)
  → 회원가입, 로그인, 토큰 재발급, 내 정보 API

Phase 4 (Admin API)
  → 관리자 회원 조회/관리, 감사 로그

Phase 5 (Operation API)
  → 역할 변경, 강제 로그아웃, 계정 잠금 해제

Phase 6 (Advanced)
  → Rate Limiting, Event-Driven 로그, 캐싱, Swagger

Phase 7 (Testing)
  → 단위/통합 테스트, 동시성 테스트
```

**각 Phase 작업지시서 구조:**
- Step별 구현 체크리스트
- 파일 경로와 클래스명 명시
- 의존성 명시 (이전 Phase 완료 필요)
- 검증 방법

**작업지시서 작성 과정:**
- "Phase 1은 어떤 순서로 작업해야 할까?"
- "Entity를 먼저 만들까, Repository를 먼저 만들까?"
- "QueryDSL 설정은 어느 Phase에 넣는 게 맞나?"

### 4단계: 모듈별 구현

작업지시서를 따라 **전체 구조를 먼저 잡고, 모듈별로 순차 구현**했습니다.

**구현 방식:**

**1. 전체 구조 잡기 (Phase 1)**
```
프로젝트 초기화
  → Docker Compose (MySQL, Redis)
  → Gradle 의존성
  → 패키지 구조 (auth, member, audit, common)
  → Flyway 마이그레이션 파일
  → Entity 클래스 (Member, MemberPrivacy, AuditLog, LoginHistory)
```

**2. 공통 모듈 구현 (Phase 1-2)**
```
암호화 모듈
  → AesEncryptConverter (JPA Converter)
  → PhoneHashUtil
  → MaskingUtil

보안 모듈
  → JwtProvider
  → SecurityConfig
  → CustomUserDetails
```

**3. 도메인별 모듈 구현 (Phase 3-6)**
```
각 모듈마다:
  1. Repository 인터페이스
  2. DTO 정의
  3. Service 비즈니스 로직
  4. Controller API 엔드포인트
  5. Exception 처리
  6. 단위 테스트
```

**Claude와의 협업 방식:**
- "Phase 2의 JwtProvider 구현해줘. 설계 문서 대로 Access 15분, Refresh 7일"
- "MemberService의 signup 메서드, table-spec.md의 제약 조건 모두 반영해서"
- "AdminMemberController, api-specification.md의 엔드포인트 그대로 구현"

**장점:**
- 설계가 먼저 확정되어 있어서 **중간에 구조 변경 없음**
- Phase별로 명확한 경계가 있어서 **의존성 관리 용이**
- 문서 → 코드 순서라서 **코드가 문서와 일치**

### 5단계: 리팩토링 및 개선

구현 중 발견한 문제점들을 Claude와 논의하면서 개선했습니다.

**실제 리팩토링 사례:**

**1. 중복 API 정리**
- 문제: unlock API와 reset-login-count API 기능 중복
- 논의: "unlock만 있으면 되는 거 아니야?"
- 해결: reset-login-count 제거, unlock으로 통합

**2. 동시성 처리**
- 문제: save() 사용 시 동시 가입 요청에서 중복 데이터 저장 가능
- 논의: "트랜잭션 커밋 전까지 UNIQUE 제약 위반을 못 잡네?"
- 해결: saveAndFlush()로 변경, 즉시 제약 위반 감지

**3. Event-Driven 감사 로그**
- 문제: Service에서 직접 감사 로그 INSERT 시 결합도 높음
- 논의: "감사 로그가 실패하면 비즈니스 로직도 롤백되나?"
- 해결: @TransactionalEventListener(AFTER_COMMIT) 사용

**4. Refresh Token Rotation**
- 문제: 동시 재발급 요청 시 정상 재시도를 공격으로 오판 가능
- 논의: "Race Condition을 어떻게 처리?"
- 해결: Redis 기반 토큰 재사용 감지 구현

---

## 핵심 차이점: 일반 AI 코딩 vs 설계 우선 방식

**일반적인 AI 코딩 어시스턴트 사용:**
```
요구사항 설명 → AI가 코드 생성 → 리뷰 및 수정 → 반복
(Bottom-up, 코드 먼저)
```

**이 프로젝트의 방식:**
```
1. 기술 논의 → 스펙 정의
2. 설계 문서 작성 (SDD)
3. 작업지시서 작성 (Phase별)
4. 전체 구조 → 모듈별 구현
5. 리팩토링 및 개선
(Top-down, 설계 먼저)
```

**이 방식의 장점:**
- 중간에 아키텍처 변경 없음
- 문서와 코드가 일치
- Phase별로 명확한 진행 상황 파악
- 협업 시 작업 분담 용이 (Phase 단위로 분리 가능)

---

## Claude의 역할

**설계 단계:**
- 기술적 옵션 제시 및 트레이드오프 분석
- 설계 문서 초안 작성
- 기술적 근거와 표준 제시 (NIST, OWASP, RFC 등)

**구현 단계:**
- 설계 문서 기반 코드 생성
- 보일러플레이트 작성 (Entity, DTO, Repository)
- 비즈니스 로직 구현

**리팩토링 단계:**
- 코드 중복 발견 및 개선 제안
- 동시성, 보안 이슈 논의
- 테스트 코드 작성

---

## 결론

이 프로젝트는 **"AI에게 코드 생성 시키기"**가 아니라, **"AI와 함께 설계하고, 설계 기반으로 체계적으로 구현하기"** 방식으로 진행했습니다.

설계 문서가 먼저 완성되었기 때문에, 코드는 설계를 따라가기만 하면 되었고, 중간에 큰 변경 없이 안정적으로 개발할 수 있었습니다.
