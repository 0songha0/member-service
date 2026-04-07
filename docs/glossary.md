# 용어 정의서

## 목적

이 문서는 회원 서비스에서 사용하는 핵심 도메인 용어를 일관되게 사용하기 위한 기준 문서다.
기획, 개발, QA, 운영 문서에서 동일한 용어를 같은 의미로 사용한다.

---

## 핵심 용어

| 용어 | 영문/코드 | 정의 | 비고 |
|------|-----------|------|------|
| 회원 | Member | 서비스에 가입한 사용자 | 일반 사용자와 관리자를 모두 포함 |
| 관리자 | Admin | `member.role=ADMIN` 인 회원 | 별도 테이블이 아닌 member의 역할 값 |
| 일반 회원 | User | `member.role=USER` 인 회원 | 기본 역할 |
| 회원 ID | Member ID | 회원을 식별하는 내부 PK 값 | `member.id` |
| 이메일 | Email | 로그인 식별자로 사용하는 값 | 평문 저장, 정규화 후 비교 |
| 정규화된 이메일 | Normalized Email | 소문자 변환 + trim 적용된 이메일 | 중복 확인과 로그인 비교 기준 |
| 닉네임 | Nickname | 서비스 내 표시명 | UNIQUE 제약 대상 |
| 전화번호 해시 | Phone Hash | 정규화한 전화번호의 SHA-256 해시값 | `member_privacy.phone_hash`, 중복 확인 기준 |
| 민감정보 | Sensitive Information | 이름, 전화번호, 생년월일 등 직접 식별 가능 정보 | `member_privacy`에 저장 |
| 회원 개인정보 | Member Privacy | 암호화된 민감정보 묶음 | `member_privacy` 테이블. "민감 개인정보"도 같은 의미로 사용 |
| 감사 로그 | Audit Log | 민감 작업에 대한 추적 기록 | append-only |
| 로그인 이력 | Login History | 로그인 시도(성공/실패) 기록 | `login_history` 테이블, append-only |
| 작업 수행자 | Actor | 감사 로그에 기록되는 작업의 실제 수행자 | `audit_log.actor_id`, `actor_role` |
| 작업 대상 회원 | Target Member | 감사 로그에서 작업 대상이 되는 회원 | `audit_log.target_member_id` |
| 회원 상태 | Member Status | 회원 계정의 현재 상태 | `ACTIVE`, `DORMANT`, `SUSPENDED`, `LOCKED`, `WITHDRAWN` |
| 회원 역할 | Member Role | 회원 권한 레벨 | `USER`, `ADMIN` |
| 활성 | ACTIVE | 정상 로그인 및 서비스 이용이 가능한 상태 | 기본 상태 |
| 휴면 | DORMANT | 장기 미로그인 등으로 비활성 처리된 상태 | 로그인 성공 시 `ACTIVE` 복귀 |
| 정지 | SUSPENDED | 운영 정책에 따라 이용이 제한된 상태 | 로그인 불가 |
| 잠금 | LOCKED | 로그인 실패 누적 등으로 일시 잠긴 상태 | `locked_until` 경과 전 로그인 불가 |
| 탈퇴 | WITHDRAWN | 회원이 탈퇴 처리된 상태 | 개인정보 파기 배치 대상 |
| 잠금 만료 시각 | locked_until | 잠금이 자동 해제될 기준 시각 | `status=LOCKED`일 때만 의미 있음 |
| 마지막 로그인 시각 | last_login_at | 마지막으로 로그인에 성공한 시각 | 휴면 판별 기준 |
| 탈퇴 시각 | withdrawn_at | 탈퇴 처리된 시각 | 파기 배치 기준 |
| 회원가입 | Sign Up | 신규 회원 생성 행위 | API 진입은 auth, 실질 생성은 member 도메인 |
| 로그인 | Login | 이메일/비밀번호 검증 후 토큰 발급 | 성공 시 마지막 로그인 시각 갱신 가능 |
| 로그아웃 | Logout | 현재 세션의 Refresh Token을 무효화하는 행위 | Access Token은 자연 만료 |
| 전체 로그아웃 | Logout All | 특정 회원의 모든 Refresh Token을 무효화하는 행위 | 모든 디바이스 세션 종료 |
| 강제 로그아웃 | Force Logout | 관리자가 특정 회원의 모든 세션을 즉시 종료시키는 행위 | Admin API로 수행 |
| 역할 변경 | Role Change | 관리자가 회원의 역할을 `USER` 와 `ADMIN` 사이에서 변경하는 행위 | 감사 로그 기록 대상 |
| 잠금 해제 | Unlock | `LOCKED` 상태의 회원을 `ACTIVE` 로 되돌리는 행위 | 로그인 실패 카운트 초기화 포함 |
| Access Token | Access Token | 짧은 수명의 인증 토큰 | 기본 만료 15분 |
| Refresh Token | Refresh Token | 재발급용 장수명 토큰 | Redis에서만 관리 |
| 토큰 재발급 | Token Reissue | Refresh Token으로 새 토큰 쌍을 발급하는 행위 | Rotation 적용 |
| 토큰 재사용 감지 | Token Reuse Detection | 이미 폐기된 Refresh Token 사용 시도를 탐지하는 것 | 전체 세션 무효화 트리거 |
| 세션 목록 | Session Set | 회원별 활성 Refresh Token jti 집합 | Redis `user_sessions:{memberId}` |
| 로그인 실패 카운트 | Login Attempt Count | 로그인 실패 횟수 누적 값 | Redis에서 TTL과 함께 관리 |
| Rate Limit | Rate Limit | 단위 시간당 요청 횟수 제한 | Redis 기반 |
| 회원 캐시 | Member Cache | 비민감 회원 상세 정보를 저장하는 캐시 | Redis `member:{memberId}` |
| 마스킹 | Masking | 노출 가능한 정보만 일부 표시하는 처리 | 예: 이메일 일부 가림 |
| 익명화 | Anonymization | 재식별이 불가능하도록 값을 치환하는 처리 | 탈퇴 후 파기 시 사용 |
| 논리적 참조 | Logical Reference | FK 없이 값만 참조하는 관계 | `audit_log`가 member를 참조하는 방식 |

---

## 상태 용어 상세

| 상태 값 | 한글명 | 의미 | 로그인 가능 여부 |
|---------|--------|------|------------------|
| `ACTIVE` | 활성 | 정상 이용 상태 | 가능 |
| `DORMANT` | 휴면 | 장기 미로그인 등으로 비활성화된 상태 | 성공 시 자동 복귀 후 가능 |
| `SUSPENDED` | 정지 | 정책 위반 등으로 제한된 상태 | 불가 |
| `LOCKED` | 잠금 | 로그인 실패 누적 등으로 일시 제한된 상태 | `locked_until` 전에는 불가 |
| `WITHDRAWN` | 탈퇴 | 탈퇴 처리 완료 상태 | 불가 |

---

## 문서 표기 원칙

| 표기 대상 | 권장 표기 |
|-----------|-----------|
| 테이블 | `member`, `member_privacy`, `audit_log`, `login_history` |
| 컬럼 | `member.email`, `audit_log.actor_id` 처럼 `테이블.컬럼` 형식 |
| enum 값 | 코드값 그대로 표기 (`ACTIVE`, `ADMIN`) |
| API 응답 필드 | JSON 필드명 그대로 camelCase 사용 |
| 사용자 노출 문구 | 한글 우선, 필요 시 괄호로 코드값 병기 |
