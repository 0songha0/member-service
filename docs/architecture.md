# 시스템 아키텍처

## 전체 시스템 구성도

```mermaid
graph TB
    subgraph "Client Layer"
        WebApp[Web Application]
        MobileApp[Mobile Application]
    end

    subgraph "API Gateway"
        CORS[CORS Filter]
        RateLimit[Rate Limit Interceptor]
        Security[Security Filter Chain]
    end

    subgraph "Application Layer"
        AuthController[Auth Controller]
        MemberController[Member Controller]
        AdminController[Admin Controller]

        AuthService[Auth Service]
        MemberService[Member Service]
        AdminService[Admin Service]
        AuditService[Audit Service]
    end

    subgraph "Domain Layer"
        Member[Member Entity]
        Privacy[Member Privacy Entity]
        LoginHistory[Login History Entity]
        AuditLog[Audit Log Entity]
    end

    subgraph "Infrastructure Layer"
        MySQL[(MySQL Database)]
        Redis[(Redis Cache/Session)]
    end

    WebApp -->|HTTPS| CORS
    MobileApp -->|HTTPS| CORS

    CORS --> RateLimit
    RateLimit --> Security

    Security --> AuthController
    Security --> MemberController
    Security --> AdminController

    AuthController --> AuthService
    MemberController --> MemberService
    AdminController --> AdminService

    AuthService --> Member
    MemberService --> Member
    MemberService --> Privacy
    AdminService --> Member
    AdminService --> Privacy

    AuthService --> LoginHistory
    AdminService --> AuditLog
    AuditService --> AuditLog

    Member --> MySQL
    Privacy --> MySQL
    LoginHistory --> MySQL
    AuditLog --> MySQL

    AuthService --> Redis
    MemberService --> Redis
    AdminService --> Redis
```

## 핵심 플로우 다이어그램

### 1. 인증 플로우
- 로그인 → JWT 발급 → Redis 세션 저장
- Access Token (15분) + Refresh Token (7일)
- 토큰 재발급 시 Refresh Token 검증

### 2. 캐싱 플로우
- Cache-Aside 패턴
- TTL 10분 자동 만료
- 수정 시 캐시 무효화

### 3. Rate Limiting 플로우
- Redis INCR + EXPIRE
- IP 기반 (회원가입, 로그인)
- 사용자 기반 (일반 API)

### 4. 감사 로그 플로우
- Event-Driven Architecture
- @TransactionalEventListener (AFTER_COMMIT)
- 비즈니스 로직과 분리된 독립 트랜잭션

자세한 다이어그램은 README.md를 참고하세요.
