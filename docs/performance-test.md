# 성능 테스트 결과

## 테스트 환경

- 도구: k6 (Docker)
- 프로파일: loadtest (Rate Limit 완화: 1000회/분)
- DB: MySQL 8.0 (로컬)
- Redis: 7-alpine (로컬)

## Smoke Test 결과

**시나리오:**
- Virtual Users: 5명
- 실행 시간: 30초
- 요청 간격: 2초

**결과:**
```
✓ 전체 체크: 150/150 (100%)
✓ 실패율: 0%
✓ 총 요청: 75개
✓ p(95) 응답 시간: 409.2ms (목표 1초 이내)
✓ 평균 응답 시간: 127.5ms
```

**검증 항목:**
- ✓ status is 201
- ✓ response has memberId

## 실행 방법

### 1. 앱 시작 (loadtest 프로파일)
```bash
./gradlew bootRun --args='--spring.profiles.active=loadtest'
```

### 2. k6 실행
```bash
# Docker 사용 (k6 설치 불필요)
docker run --rm -i --add-host=host.docker.internal:host-gateway \
  grafana/k6 run -e BASE_URL=http://host.docker.internal:8080 \
  - < loadtest/signup-smoke-test.js

# 또는 로컬 k6 설치 시
k6 run loadtest/signup-smoke-test.js
```

## 결론

- 5명의 동시 사용자 환경에서 30초간 안정적으로 동작
- 모든 회원가입 요청 성공 (중복 검증 정상 동작)
- 응답 시간 목표 달성 (95% 요청이 500ms 이내)
