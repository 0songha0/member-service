# API 명세서

## 공통 사항

### Base URL

```
/api/v1
```

### 공통 응답 형식

**성공 응답:**
```json
{
  "success": true,
  "data": { ... }
}
```

**성공 응답 (페이지네이션):**
```json
{
  "success": true,
  "data": {
    "content": [ ... ],
    "page": 0,
    "size": 20,
    "totalElements": 150,
    "totalPages": 8
  }
}
```

**에러 응답:**
```json
{
  "success": false,
  "error": {
    "code": "AUTH_001",
    "message": "이메일 또는 비밀번호가 올바르지 않습니다."
  }
}
```

### 인증 헤더

```
Authorization: Bearer {accessToken}
```

### 공통 HTTP 상태 코드

| 상태 코드 | 의미 | 사용 상황 |
|-----------|------|-----------|
| 200 | OK | 조회/수정 성공 |
| 201 | Created | 생성 성공 (회원가입) |
| 204 | No Content | 로그아웃 |
| 400 | Bad Request | 요청 유효성 검증 실패 |
| 401 | Unauthorized | 인증 실패 (토큰 없음/만료/로그인 불가 상태) |
| 403 | Forbidden | 인증은 됐지만 권한 부족 (예: USER가 /admin/** 접근) |
| 404 | Not Found | 리소스 없음 |
| 409 | Conflict | 중복 (이메일, 닉네임) |
| 429 | Too Many Requests | Rate Limit 초과 |
| 500 | Internal Server Error | 서버 오류 |

> **401 vs 403 구분 원칙:** 401은 "누구인지 모르겠다" (인증 실패, 토큰 문제, 로그인 불가 상태), 403은 "누구인지는 알지만 권한이 없다" (역할 부족).

> **공통 에러 코드 적용 원칙:** 인증이 필요한 모든 API에는 `COMMON_002`(인증 필요, 401)와 `COMMON_003`(접근 권한 없음, 403)이 공통적으로 적용된다. 각 API의 에러 코드 표에는 해당 API 고유의 도메인 에러만 기재한다.

---

## 1. Auth API (`/api/v1/auth`)

> 컨트롤러: `AuthController`
> `/auth` 하위 API는 일괄 permitAll이 아니라, 엔드포인트별로 인증 요구사항이 다르다.

| 엔드포인트 | 인증 요구 |
|-----------|-----------|
| POST /auth/signup | 인증 불필요 |
| POST /auth/login | 인증 불필요 |
| POST /auth/reissue | 인증 불필요 (단, 유효한 refresh token 필요) |
| POST /auth/logout | **인증 필요** |
| POST /auth/logout-all | **인증 필요** |

---

### 1.1 회원가입

**`POST /api/v1/auth/signup`** — 인증 불필요

회원을 생성한다. AuthController에서 요청을 수신하고, MemberService에 위임하여 처리한다.

**Request Body:**
```json
{
  "email": "user@example.com",
  "password": "Password1!",
  "nickname": "홍길동",
  "name": "홍길동",
  "phone": "01012345678",
  "birthDate": "1990-01-15"
}
```

**유효성 검증:**

| 필드 | 규칙 |
|------|------|
| email | 이메일 형식, 최대 255자 |
| password | 최소 8자, 영문 대소문자 + 숫자 + 특수문자 각 1개 이상 |
| nickname | 2~20자, 한글/영문/숫자 |
| name | 2~50자 |
| phone | 숫자만, 10~11자리 |
| birthDate | yyyy-MM-dd 형식, 과거 날짜 |

> email은 저장 전 소문자 변환 + trim 정규화를 적용한다. 중복 확인도 정규화된 값 기준으로 수행한다.

**Response: `201 Created`**
```json
{
  "success": true,
  "data": {
    "memberId": 1,
    "email": "us***@example.com",
    "nickname": "홍길동"
  }
}
```

**에러 코드:**

| 코드 | 상황 |
|------|------|
| MEMBER_001 | 이미 사용 중인 이메일 (409) |
| MEMBER_002 | 이미 사용 중인 닉네임 (409) |
| MEMBER_010 | 이미 사용 중인 휴대전화번호 (409) |
| COMMON_001 | 요청 유효성 검증 실패 (400) |

---

### 1.2 로그인

**`POST /api/v1/auth/login`** — 인증 불필요

Access Token과 Refresh Token을 발급한다.

**Request Body:**
```json
{
  "email": "user@example.com",
  "password": "Password1!"
}
```

**Response: `200 OK`**

**Headers:**
```
Set-Cookie: refreshToken=eyJhbGciOiJIUzI1NiJ9...; HttpOnly; Secure; SameSite=Strict; Max-Age=604800; Path=/api/v1/auth
```

**Body:**
```json
{
  "success": true,
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "tokenType": "Bearer",
    "expiresIn": 900
  }
}
```

**토큰 저장 방식:**
- **Access Token**: JSON 응답 → 클라이언트가 LocalStorage 저장
- **Refresh Token**: `Set-Cookie` 헤더 → 브라우저가 HttpOnly Cookie로 자동 저장 (XSS 방어)

**휴면 계정 처리:**

휴면(`DORMANT`) 상태의 회원이 로그인에 성공하면, 자동으로 `ACTIVE`로 전환한 후 토큰을 발급한다. 별도 복귀 절차를 요구하지 않는다.

**에러 코드:**

| 코드 | 상황 |
|------|------|
| AUTH_001 | 이메일 또는 비밀번호 불일치 (401) |
| AUTH_002 | 계정 잠금 상태 (401) |
| AUTH_003 | 탈퇴한 계정 (401) |
| AUTH_004 | 정지된 계정 (401) |

> 보안 참고: 이메일이 없는 경우와 비밀번호가 틀린 경우를 구분하지 않고 동일한 AUTH_001을 반환한다.

---

### 1.3 토큰 재발급

**`POST /api/v1/auth/reissue`** — 인증 불필요, 유효한 Refresh Token (Cookie) 필요

Refresh Token으로 새 Access Token + Refresh Token을 발급한다 (Rotation).

> Access Token이 만료된 상태에서 호출하므로 Authorization 헤더를 요구하지 않는다. Refresh Token은 HttpOnly Cookie에서 자동 전송된다.

**Request Headers:**
```
Cookie: refreshToken=eyJhbGciOiJIUzI1NiJ9...
```

**Request Body:**
```json
{}
```
> Body는 비어있음. Refresh Token은 Cookie에서 자동 전송.

**Response: `200 OK`**

**Headers:**
```
Set-Cookie: refreshToken=eyJhbGciOiJIUzI1NiJ9...; HttpOnly; Secure; SameSite=Strict; Max-Age=604800; Path=/api/v1/auth
```

**Body:**
```json
{
  "success": true,
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "tokenType": "Bearer",
    "expiresIn": 900
  }
}
```

**클라이언트 구현:**
```javascript
// Refresh Token은 Cookie에 있으므로 credentials: 'include' 필수
fetch('/api/v1/auth/reissue', {
  method: 'POST',
  credentials: 'include'  // Cookie 포함
});
```

**에러 코드:**

| 코드 | 상황 |
|------|------|
| AUTH_005 | 유효하지 않은 Refresh Token (401) |
| AUTH_006 | 만료된 Refresh Token (401) |
| AUTH_007 | 재사용 감지 — 전체 세션 폐기 후 거부 (401) |

---

### 1.4 로그아웃

**`POST /api/v1/auth/logout`** — **인증 필요**

현재 세션(Refresh Token)을 폐기한다.

> 로그아웃은 호출자 본인 확인을 위해 Access Token을 사용하고, 폐기할 세션 식별을 위해 Cookie의 Refresh Token을 사용한다.

**Request Headers:**
```
Authorization: Bearer {accessToken}
Cookie: refreshToken=eyJhbGciOiJIUzI1NiJ9...
```

**Request Body:**
```json
{}
```

**Response: `204 No Content`**

**Response Headers:**
```
Set-Cookie: refreshToken=; HttpOnly; Secure; SameSite=Strict; Max-Age=0; Path=/api/v1/auth
```
> Cookie 삭제 (Max-Age=0)

> Access Token의 사용자와 Refresh Token의 소유자가 일치하지 않으면 유효하지 않은 요청으로 거부한다.

**에러 코드:**

| 코드 | 상황 |
|------|------|
| AUTH_005 | 유효하지 않은 Refresh Token (401) |
| AUTH_006 | 만료된 Refresh Token (401) |

---

### 1.5 전체 로그아웃

**`POST /api/v1/auth/logout-all`** — **인증 필요**

해당 사용자의 모든 디바이스에서 로그아웃한다 (전체 Refresh Token 폐기).

> 현재 인증된 사용자의 userId를 기준으로 `user_sessions:{userId}`의 모든 refresh token을 폐기한다.

**Request Header:** `Authorization: Bearer {accessToken}`

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "revokedSessionCount": 4
  }
}
```

---

## 2. Member API — User (`/api/v1/members/me`)

> 접근 권한: **인증 필요** (USER, ADMIN — 본인 정보만)
> 컨트롤러: `MemberController`

> **이메일 변경 정책:** 이메일은 로그인 식별자이므로 변경 기능을 제공하지 않는다.

---

### 2.1 내 정보 조회

**`GET /api/v1/members/me`**

로그인한 사용자의 프로필 정보를 조회한다. 민감정보는 마스킹 처리된다.

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "memberId": 1,
    "email": "us***@example.com",
    "nickname": "홍길동",
    "name": "홍**",
    "phone": "010-****-5678",
    "birthDate": "1990-**-**",
    "role": "USER",
    "status": "ACTIVE",
    "createdAt": "2024-01-15T10:30:00"
  }
}
```

---

### 2.2 내 정보 수정

**`PATCH /api/v1/members/me`**

닉네임을 수정한다. 민감 개인정보(이름, 전화번호 등) 변경은 별도 API(`/me/privacy`)로 분리.

**Request Body:**
```json
{
  "nickname": "새닉네임"
}
```

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "memberId": 1,
    "nickname": "새닉네임"
  }
}
```

**에러 코드:**

| 코드 | 상황 |
|------|------|
| MEMBER_002 | 이미 사용 중인 닉네임 (409) |

---

### 2.3 내 개인정보 수정

**`PATCH /api/v1/members/me/privacy`**

암호화 저장되는 민감 개인정보를 수정한다.

**Request Body:**
```json
{
  "name": "김길동",
  "phone": "01098765432",
  "birthDate": "1990-01-15"
}
```

모든 필드는 optional. 전달된 필드만 업데이트.

> 전달된 필드에 한해 회원가입과 동일한 유효성 검증을 적용한다: name 2~50자, phone 숫자만 10~11자리, birthDate yyyy-MM-dd 형식 + 과거 날짜.

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "memberId": 1,
    "name": "김**",
    "phone": "010-****-5432",
    "birthDate": "1990-**-**"
  }
}
```

---

### 2.4 비밀번호 변경

**`PUT /api/v1/members/me/password`**

비밀번호를 변경하고 모든 세션을 폐기한다 (현재 세션 포함).
클라이언트는 응답 후 재로그인해야 한다.

**Request Body:**
```json
{
  "currentPassword": "OldPassword1!",
  "newPassword": "NewPassword2@"
}
```

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "message": "비밀번호가 변경되었습니다. 다시 로그인해 주세요.",
    "revokedSessionCount": 3
  }
}
```

**에러 코드:**

| 코드 | 상황 |
|------|------|
| MEMBER_008 | 현재 비밀번호 불일치 (400) |
| MEMBER_003 | 새 비밀번호 유효성 검증 실패 (400) |
| MEMBER_004 | 현재 비밀번호와 동일 (400) |

---

### 2.5 회원 탈퇴

**`POST /api/v1/members/me/withdraw`**

회원을 탈퇴 처리한다 (soft delete). 비밀번호 재확인을 요구한다.

> DELETE 메서드에 request body를 넣는 것은 일부 클라이언트/프록시 환경에서 문제가 될 수 있으므로, 명시적 액션 API로 POST를 사용한다.

**Request Body:**
```json
{
  "password": "Password1!"
}
```

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "message": "회원 탈퇴가 완료되었습니다."
  }
}
```

**처리 내역:**
1. 비밀번호 확인
2. `status=WITHDRAWN`, `withdrawn_at=NOW()` 설정
3. 모든 Refresh Token 폐기
4. `MemberWithdrawnEvent` 발행 → 감사 로그 기록
5. 보존 정책 기간 후 스케줄러에 의해 개인정보 파기 (§6 참고)

**에러 코드:**

| 코드 | 상황 |
|------|------|
| MEMBER_008 | 비밀번호 불일치 (400) |

---

### 2.6 내 로그인 이력 조회

**`GET /api/v1/members/me/login-history`**

최근 로그인 시도 이력(성공/실패)을 조회한다. 이상 접속 탐지 및 보안 모니터링 용도.

**Query Parameters:**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---------|------|------|--------|------|
| page | int | N | 0 | 페이지 번호 (0부터) |
| size | int | N | 20 | 페이지 크기 (최대 100) |

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "content": [
      {
        "id": 1,
        "result": "SUCCESS",
        "ipAddress": "192.168.1.1",
        "userAgent": "Mozilla/5.0 ...",
        "createdAt": "2024-06-01T14:00:00"
      },
      {
        "id": 2,
        "result": "FAIL_PASSWORD",
        "ipAddress": "10.0.0.1",
        "userAgent": "Mozilla/5.0 ...",
        "createdAt": "2024-06-01T13:55:00"
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 45,
    "totalPages": 3
  }
}
```

> 본인의 로그인 이력만 조회 가능하며, `member_id`로 자동 필터링된다.
> 실패 사유(`result`)는 본인 이력 조회 시에만 구분하여 표시한다.

---

## 3. Admin Member API (`/api/v1/admin/members`)

> 접근 권한: **인증 필요, ADMIN 역할**
> 컨트롤러: `AdminMemberController`

---

### 3.1 회원 목록 조회

**`GET /api/v1/admin/members`**

회원 목록을 페이지네이션과 검색 조건으로 조회한다. 모든 개인정보는 마스킹 처리된다.

**Query Parameters:**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---------|------|------|--------|------|
| page | int | N | 0 | 페이지 번호 (0부터) |
| size | int | N | 20 | 페이지 크기 (최대 100) |
| status | String | N | - | 상태 필터 (`ACTIVE` \| `DORMANT` \| `SUSPENDED` \| `LOCKED` \| `WITHDRAWN`) |
| role | String | N | - | 역할 필터 (`USER` \| `ADMIN`) |
| email | String | N | - | 이메일 부분 검색 (정규화된 저장값 기준, 대소문자 비민감) |
| nickname | String | N | - | 닉네임 부분 검색 (대소문자 비민감, DB collation 기준) |
| startDate | LocalDate | N | - | 가입일 시작 범위 |
| endDate | LocalDate | N | - | 가입일 종료 범위 |
| sort | String | N | createdAt,desc | 정렬 기준 |

**허용되는 정렬 필드:** `createdAt`, `lastLoginAt`, `nickname`

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "content": [
      {
        "memberId": 1,
        "email": "us***@example.com",
        "nickname": "홍길동",
        "name": "홍**",
        "role": "USER",
        "status": "ACTIVE",
        "lastLoginAt": "2024-06-01T14:00:00",
        "createdAt": "2024-01-15T10:30:00"
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 150,
    "totalPages": 8
  }
}
```

---

### 3.2 회원 상세 조회

**`GET /api/v1/admin/members/{memberId}`**

특정 회원의 상세 정보를 조회한다. 개인정보는 마스킹 처리된다.

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "memberId": 1,
    "email": "us***@example.com",
    "nickname": "홍길동",
    "name": "홍**",
    "phone": "010-****-5678",
    "birthDate": "1990-**-**",
    "role": "USER",
    "status": "ACTIVE",
    "lastLoginAt": "2024-06-01T14:00:00",
    "createdAt": "2024-01-15T10:30:00",
    "updatedAt": "2024-06-01T14:00:00"
  }
}
```

**에러 코드:**

| 코드 | 상황 |
|------|------|
| MEMBER_005 | 존재하지 않는 회원 (404) |

---

### 3.3 회원 민감정보 조회

**`GET /api/v1/admin/members/{memberId}/sensitive`**

복호화된 원본 개인정보를 조회한다. 감사 로그가 필수로 기록된다.

> 기본 상세 조회(`/admin/members/{memberId}`)에서는 이메일도 마스킹되며, 본 API에서만 원본 이메일을 포함한 민감정보를 반환한다.

> ADMIN 역할과 `MEMBER_SENSITIVE_READ` 권한이 필요하다. 세분화된 권한 체계를 통해 민감정보 접근을 엄격히 제어한다.

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "memberId": 1,
    "email": "user@example.com",
    "name": "홍길동",
    "phone": "01012345678",
    "birthDate": "1990-01-15"
  }
}
```

**부수 효과:**
- `MemberSensitiveInfoViewedEvent` 발행
- `audit_log`에 기록: 누가, 언제, 어떤 회원의 어떤 필드를 조회했는지

**에러 코드:**

| 코드 | 상황 |
|------|------|
| MEMBER_005 | 존재하지 않는 회원 (404) |

---

### 3.4 회원 상태 변경

**`PATCH /api/v1/admin/members/{memberId}/status`**

회원의 상태를 변경한다 (정지, 정지 해제, 잠금 해제 등).

**Request Body:**
```json
{
  "status": "SUSPENDED",
  "reason": "비정상 활동 감지"
}
```

> `reason`은 필수 필드이다. 모든 상태 변경에 사유를 기록하여 감사 로그의 운영 품질을 보장한다.

**허용되는 상태 전이:**

| 현재 상태 | 변경 가능 상태 |
|-----------|--------------|
| ACTIVE | SUSPENDED |
| SUSPENDED | ACTIVE |
| LOCKED | ACTIVE |
| DORMANT | ACTIVE |

> 관리자는 운영상 필요한 최소 상태 전이만 수행할 수 있다. LOCKED와 DORMANT는 주로 시스템 이벤트(로그인 실패 초과, 장기 미이용 배치)에 의해 전이되며, 관리자는 이를 ACTIVE로 복귀시키는 역할을 한다.

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "memberId": 1,
    "beforeStatus": "ACTIVE",
    "afterStatus": "SUSPENDED",
    "reason": "비정상 활동 감지",
    "updatedAt": "2024-06-15T09:00:00"
  }
}
```

**부수 효과:**
- SUSPENDED로 변경 시 → 해당 사용자의 모든 Refresh Token 폐기
- LOCKED → ACTIVE 변경 시 → `locked_until`을 null로 초기화
- `MemberStatusChangedEvent` 발행 → 감사 로그 기록

**에러 코드:**

| 코드 | 상황 |
|------|------|
| MEMBER_005 | 존재하지 않는 회원 (404) |
| MEMBER_006 | 허용되지 않는 상태 전이 (400) |
| MEMBER_007 | 탈퇴한 회원은 상태 변경 불가 (400) |

---

### 3.5 회원 감사 로그 조회

**`GET /api/v1/admin/members/{memberId}/audit-logs`**

특정 회원에 대한 감사 이력을 조회한다.

**Query Parameters:**

| 파라미터 | 타입 | 필수 | 기본값 | 설명 |
|---------|------|------|--------|------|
| page | int | N | 0 | 페이지 번호 |
| size | int | N | 20 | 페이지 크기 |
| action | String | N | - | 작업 유형 필터 |
| startDate | LocalDateTime | N | - | 시작 시각 |
| endDate | LocalDateTime | N | - | 종료 시각 |

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "content": [
      {
        "id": 42,
        "actorId": 100,
        "actorRole": "ADMIN",
        "action": "STATUS_CHANGED",
        "detail": {
          "beforeStatus": "ACTIVE",
          "afterStatus": "SUSPENDED",
          "reason": "비정상 활동 감지"
        },
        "ipAddress": "192.168.1.100",
        "createdAt": "2024-06-15T09:00:00"
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 5,
    "totalPages": 1
  }
}
```

> `detail` 필드는 DB에 TEXT(JSON 문자열)로 저장되며, API 응답 시 JSON 객체로 역직렬화하여 반환한다.

**에러 코드:**

| 코드 | 상황 |
|------|------|
| MEMBER_005 | 존재하지 않는 회원 (404) |

> 탈퇴(`WITHDRAWN`) 회원이더라도 member 행은 보존되므로, 감사 로그 조회는 정상 수행된다. 404는 member_id 자체가 존재하지 않을 때만 반환한다.

---

## 4. 에러 코드 체계

### AUTH (인증)

| 코드 | HTTP | 메시지 |
|------|------|--------|
| AUTH_001 | 401 | 이메일 또는 비밀번호가 올바르지 않습니다 |
| AUTH_002 | 401 | 계정이 잠겨 있습니다 |
| AUTH_003 | 401 | 탈퇴한 계정입니다 |
| AUTH_004 | 401 | 정지된 계정입니다 |
| AUTH_005 | 401 | Refresh Token이 유효하지 않습니다 |
| AUTH_006 | 401 | Refresh Token이 만료되었습니다 |
| AUTH_007 | 401 | 재사용된 Refresh Token이 감지되었습니다 |

> AUTH 코드는 인증/토큰/로그인 계열만 포함한다. 비밀번호 확인은 회원 도메인 행위이므로 MEMBER로 분류한다.

### MEMBER (회원)

| 코드 | HTTP | 메시지 |
|------|------|--------|
| MEMBER_001 | 409 | 이미 사용 중인 이메일입니다 |
| MEMBER_002 | 409 | 이미 사용 중인 닉네임입니다 |
| MEMBER_003 | 400 | 비밀번호 형식이 올바르지 않습니다 |
| MEMBER_004 | 400 | 현재 비밀번호와 동일한 비밀번호로 변경할 수 없습니다 |
| MEMBER_005 | 404 | 회원을 찾을 수 없습니다 |
| MEMBER_006 | 409 | 회원 상태 변경이 불가능합니다 |
| MEMBER_007 | 400 | 탈퇴한 회원은 상태를 변경할 수 없습니다 |
| MEMBER_008 | 400 | 비밀번호가 일치하지 않습니다 |
| MEMBER_009 | 400 | 개인정보가 존재하지 않습니다 |
| MEMBER_010 | 409 | 이미 사용 중인 휴대전화번호입니다 |

### COMMON (공통)

| 코드 | HTTP | 메시지 |
|------|------|--------|
| COMMON_001 | 400 | 잘못된 요청입니다 |
| COMMON_002 | 401 | 인증이 필요합니다 |
| COMMON_003 | 403 | 접근 권한이 없습니다 |
| COMMON_004 | 429 | 요청 횟수를 초과했습니다 |
| COMMON_005 | 500 | 서버 내부 오류가 발생했습니다 |

---

## 5. API 엔드포인트 요약

| Method | Endpoint | 설명 | 인증 | 권한 |
|--------|----------|------|------|------|
| POST | `/api/v1/auth/signup` | 회원가입 | 불필요 | - |
| POST | `/api/v1/auth/login` | 로그인 | 불필요 | - |
| POST | `/api/v1/auth/reissue` | 토큰 재발급 | 불필요 | - |
| POST | `/api/v1/auth/logout` | 로그아웃 | **필요** | USER, ADMIN |
| POST | `/api/v1/auth/logout-all` | 전체 로그아웃 | **필요** | USER, ADMIN |
| GET | `/api/v1/members/me` | 내 정보 조회 | 필요 | USER, ADMIN |
| PATCH | `/api/v1/members/me` | 내 정보 수정 | 필요 | USER, ADMIN |
| PATCH | `/api/v1/members/me/privacy` | 내 개인정보 수정 | 필요 | USER, ADMIN |
| PUT | `/api/v1/members/me/password` | 비밀번호 변경 | 필요 | USER, ADMIN |
| POST | `/api/v1/members/me/withdraw` | 회원 탈퇴 | 필요 | USER, ADMIN |
| GET | `/api/v1/members/me/login-history` | 내 로그인 이력 | 필요 | USER, ADMIN |
| GET | `/api/v1/admin/members` | 회원 목록 조회 | 필요 | ADMIN |
| GET | `/api/v1/admin/members/{memberId}` | 회원 상세 조회 | 필요 | ADMIN |
| GET | `/api/v1/admin/members/{memberId}/sensitive` | 민감정보 조회 | 필요 | ADMIN |
| PATCH | `/api/v1/admin/members/{memberId}/status` | 상태 변경 | 필요 | ADMIN |
| PATCH | `/api/v1/admin/members/{memberId}/role` | 역할 변경 | 필요 | ADMIN |
| POST | `/api/v1/admin/members/{memberId}/force-logout` | 강제 로그아웃 | 필요 | ADMIN |
| POST | `/api/v1/admin/members/{memberId}/unlock` | 잠금 해제 | 필요 | ADMIN |
| GET | `/api/v1/admin/members/{memberId}/sessions` | 활성 세션 조회 | 필요 | ADMIN |
| GET | `/api/v1/admin/members/{memberId}/audit-logs` | 감사 로그 조회 | 필요 | ADMIN |
| GET | `/api/v1/admin/audit-logs` | 감사 로그 검색 | 필요 | ADMIN |

---

### 3.6 회원 역할 변경

**`PATCH /api/v1/admin/members/{memberId}/role`**

회원의 역할을 변경한다 (USER ↔ ADMIN).

**권한:** `MEMBER_ROLE_CHANGE`

**Request Body:**
```json
{
  "role": "ADMIN",
  "reason": "CS 담당자 승격"
}
```

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "memberId": 2,
    "previousRole": "USER",
    "currentRole": "ADMIN",
    "reason": "CS 담당자 승격"
  }
}
```

**Error:**
- `COMMON_003`: 자기 자신의 역할 변경 시도 (403)

---

### 3.7 강제 로그아웃

**`POST /api/v1/admin/members/{memberId}/force-logout`**

특정 회원의 모든 세션을 즉시 종료한다.

**권한:** `MEMBER_SESSION_MANAGE`

**Request Body:**
```json
{
  "reason": "보안 이슈로 인한 강제 로그아웃"
}
```

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "memberId": 3,
    "revokedSessionCount": 2,
    "reason": "보안 이슈로 인한 강제 로그아웃"
  }
}
```

---

### 3.8 계정 잠금 해제

**`POST /api/v1/admin/members/{memberId}/unlock`**

로그인 실패로 잠긴 계정을 수동으로 해제한다.

**권한:** `MEMBER_STATUS_CHANGE`

**Request Body:**
```json
{
  "reason": "전화 본인 확인 완료"
}
```

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "memberId": 4,
    "status": "ACTIVE",
    "reason": "전화 본인 확인 완료"
  }
}
```

**Error:**
- `MEMBER_006`: LOCKED 상태가 아닌 계정 (400)

---

### 3.9 감사 로그 검색

**`GET /api/v1/admin/audit-logs`**

다양한 조건으로 감사 로그를 검색한다.

**권한:** `AUDIT_LOG_READ`

**Query Parameters:**

| 파라미터 | 타입 | 필수 | 설명 |
|---------|------|------|------|
| action | AuditAction | N | 작업 유형 |
| actorId | Long | N | 작업 수행자 ID |
| targetMemberId | Long | N | 대상 회원 ID |
| ipAddress | String | N | IP 주소 |
| startDate | LocalDateTime | N | 시작 시각 |
| endDate | LocalDateTime | N | 종료 시각 |
| page | int | N | 페이지 번호 (기본: 0) |
| size | int | N | 페이지 크기 (기본: 20) |

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "content": [
      {
        "id": 100,
        "actorId": 1,
        "actorRole": "ADMIN",
        "action": "ROLE_CHANGED",
        "detail": {
          "previousRole": "USER",
          "currentRole": "ADMIN",
          "reason": "승격"
        },
        "ipAddress": "192.168.1.10",
        "createdAt": "2024-06-15T10:30:00"
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 15,
    "totalPages": 1
  }
}
```


---

### 3.10 회원 활성 세션 조회

**`GET /api/v1/admin/members/{memberId}/sessions`**

특정 회원의 현재 활성 세션 목록을 조회한다.

**권한:** `MEMBER_SESSION_MANAGE`

**Response: `200 OK`**
```json
{
  "success": true,
  "data": {
    "memberId": 5,
    "sessionCount": 2,
    "sessions": [
      {
        "jti": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
        "expiresAt": "2024-06-22T10:30:00Z"
      },
      {
        "jti": "b2c3d4e5-f6a7-8901-bcde-f12345678901",
        "expiresAt": "2024-06-22T11:00:00Z"
      }
    ]
  }
}
```
