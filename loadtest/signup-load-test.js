import http from 'k6/http';
import { check, sleep } from 'k6';
import { Rate } from 'k6/metrics';

const failureRate = new Rate('failed_requests');

// 성능 테스트 시나리오
// 회원가입 API는 IP 기반 Rate Limit 5회/분이 있으므로
// 실제 부하테스트를 위해서는 Rate Limit 해제 또는 테스트 환경 설정 필요
export const options = {
  stages: [
    { duration: '30s', target: 10 },  // ramp-up: 10 VUs까지 증가
    { duration: '1m', target: 10 },   // sustained: 10 VUs 유지
    { duration: '30s', target: 20 },  // spike: 20 VUs까지 증가
    { duration: '1m', target: 20 },   // sustained: 20 VUs 유지
    { duration: '30s', target: 0 },   // ramp-down: 0까지 감소
  ],
  thresholds: {
    http_req_duration: ['p(95)<500'], // 95%의 요청이 500ms 이내 완료
    http_req_failed: ['rate<0.1'],    // 실패율 10% 미만
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

// 고유한 사용자 데이터 생성
function generateUniqueUser() {
  const timestamp = Date.now();
  const random = Math.random().toString(36).substring(2, 11);
  const vuId = __VU; // Virtual User ID
  const iterId = __ITER; // Iteration number

  // 전화번호: VU + Iteration + 랜덤으로 중복 방지
  const phoneNum = `${vuId}${iterId}${random}`.replace(/\D/g, '').substring(0, 8).padStart(8, '0');

  return {
    email: `user${vuId}_${iterId}_${random}@test.com`,
    password: 'Password1!',  // 정규식 만족: 대소문자, 숫자, 특수문자
    nickname: `user${vuId}${iterId}${random.substring(0, 5)}`,
    name: '테스트유저',
    phone: `010${phoneNum}`,
    birthDate: '1995-10-21'
  };
}

export default function () {
  const user = generateUniqueUser();

  const payload = JSON.stringify(user);
  const params = {
    headers: {
      'Content-Type': 'application/json',
    },
  };

  const res = http.post(`${BASE_URL}/api/v1/auth/signup`, payload, params);

  // 응답 검증
  const checkRes = check(res, {
    'status is 201': (r) => r.status === 201,
    'response has success': (r) => {
      try {
        const body = JSON.parse(r.body);
        return body.success === true;
      } catch (e) {
        return false;
      }
    },
    'response time < 500ms': (r) => r.timings.duration < 500,
  });

  failureRate.add(!checkRes);

  // Rate Limit 고려한 대기 시간
  // IP 기반 5회/분이므로 실제로는 12초에 1번 정도만 성공
  // 여기서는 부하를 주기 위해 1초 대기
  sleep(1);
}
