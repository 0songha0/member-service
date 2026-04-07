# 작업 가이드 (Work Guide)

> **참고:** 이 디렉토리의 문서들은 **초기 구현 계획 및 작업 가이드**입니다.
> 최종 기준 문서는 상위 디렉토리의 메인 문서를 참고하세요:
> - **기술 의사결정**: `docs/DECISIONS.md`
> - **API 명세**: `docs/api-specification.md`
> - **테이블 스키마**: `docs/table-spec.md`
> - **용어 정의**: `docs/glossary.md`
> - **아키텍처**: `docs/architecture.md`

이 디렉토리는 설계 문서를 기반으로 한 **단계별 구현 작업 가이드**입니다.
각 Phase는 의존 관계 순서대로 정렬되어 있으며, Phase 내부의 Step은 순차적으로 진행합니다.

## 참조 설계 문서

| 문서 | 역할 |
|------|------|
| `docs/architecture.md` | 전체 아키텍처, 인증/인가, 보안, 트래픽 설계 |
| `docs/table-spec.md` | 테이블, 인덱스, Redis 구조 |
| `docs/api-specification.md` | API 명세, 요청/응답, 에러 코드 |
| `docs/DECISIONS.md` | 기술 선택 근거 |

---

## Phase 구조

| Phase | 파일 | 내용 | 선행 조건 |
|-------|------|------|-----------|
| 1 | [phase-1-infrastructure.md](phase-1-infrastructure.md) | 프로젝트 초기화, Docker, 공통 모듈, Flyway, 엔티티 | 없음 |
| 2 | [phase-2-auth-security.md](phase-2-auth-security.md) | JWT, Security Filter, 암호화, 로그인 시도 관리 | Phase 1 |
| 3 | [phase-3-core-api.md](phase-3-core-api.md) | 회원가입, 로그인, 토큰 재발급, 로그아웃, 내 정보 API | Phase 2 |
| 4 | [phase-4-admin-api.md](phase-4-admin-api.md) | 관리자 회원 관리 API (목록, 상세, 민감정보, 상태 변경, 감사 로그) | Phase 3 |
| 5 | [phase-5-operation-api.md](phase-5-operation-api.md) | 운영 관리 API (역할 변경, 강제 로그아웃, 잠금 해제, 감사 로그 검색) | Phase 4 |
| 6 | [phase-6-advanced.md](phase-6-advanced.md) | Rate Limiting, 감사 로그 이벤트, 캐싱, Swagger | Phase 3 |
| 7 | [phase-7-testing.md](phase-7-testing.md) | 단위 테스트, 통합 테스트, E2E 테스트 | Phase 4, 5, 6 |

> Phase 5와 6은 Phase 4 이후 병렬 진행 가능합니다.

---

## 작업 흐름

```
Phase 1 (기반 인프라)
    │
Phase 2 (인증/보안)
    │
Phase 3 (핵심 API)
    │
Phase 4 (Admin API)
    ├──────────────┬──────────────┐
Phase 5 (운영 API)   Phase 6 (부가 기능)
    └──────────────┴──────────────┘
                 │
           Phase 7 (테스트)
```

## 체크리스트 사용법

각 Phase 문서의 Step마다 `[ ]` 체크박스가 있습니다.
작업 완료 시 `[x]`로 변경하여 진행 상황을 추적합니다.
