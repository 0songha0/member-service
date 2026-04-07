import http from 'k6/http';
import { check, sleep } from 'k6';

// 스모크 테스트: 기본 동작 확인
// 소규모 부하로 시스템이 정상 동작하는지 검증
export const options = {
  vus: 5,           // 5명의 가상 사용자
  duration: '30s',  // 30초간 실행
  thresholds: {
    http_req_duration: ['p(95)<1000'], // 95%의 요청이 1초 이내
    http_req_failed: ['rate<0.01'],     // 실패율 1% 미만
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

// 고유한 사용자 데이터 생성
function generateUniqueUser() {
  const timestamp = Date.now();
  const random = Math.random().toString(36).substring(2, 11);
  const vuId = __VU;
  const iterId = __ITER;

  // 전화번호: VU + Iteration + 랜덤으로 중복 방지
  const phoneNum = `${vuId}${iterId}${random}`.replace(/\D/g, '').substring(0, 8).padStart(8, '0');

  return {
    email: `smoke${vuId}_${iterId}_${random}@test.com`,
    password: 'Password1!',
    nickname: `smoke${vuId}${iterId}${random.substring(0, 5)}`,
    name: '스모크테스트',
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

  check(res, {
    'status is 201': (r) => r.status === 201,
    'response has memberId': (r) => {
      try {
        const body = JSON.parse(r.body);
        return body.data && body.data.memberId !== undefined;
      } catch (e) {
        return false;
      }
    },
  });

  // 요청 간 간격 (Rate Limit 고려)
  sleep(2);
}
