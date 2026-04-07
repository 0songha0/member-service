package com.membership.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.membership.common.security.JwtProvider;
import java.lang.reflect.Method;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

/**
 * Rate Limit 인터셉터 검증
 */
@ExtendWith(MockitoExtension.class)
class RateLimitInterceptorTest {

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private JwtProvider jwtProvider;

    private RateLimitInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new RateLimitInterceptor(stringRedisTemplate, new ObjectMapper(), jwtProvider, 10, 5, 60);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void blocksRequestWhenLimitExceeded() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(valueOperations.increment("rate:login:ip:127.0.0.1")).thenReturn(11L);

        boolean result = interceptor.preHandle(request, response, handlerMethod("login"));

        assertThat(result).isFalse();
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getContentAsString()).contains("COMMON_004");
    }

    @Test
    void usesUserIdForGeneralLimitWhenValidTokenExists() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer token");
        request.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(jwtProvider.validateToken("token")).thenReturn(true);
        when(jwtProvider.getUserId("token")).thenReturn(1L);
        when(valueOperations.increment("rate:general:user:1")).thenReturn(1L);

        boolean result = interceptor.preHandle(request, response, handlerMethod("general"));

        assertThat(result).isTrue();
        verify(stringRedisTemplate).expire("rate:general:user:1", java.time.Duration.ofMinutes(1));
        verify(valueOperations, never()).increment("rate:general:ip:127.0.0.1");
    }

    private HandlerMethod handlerMethod(String methodName) throws NoSuchMethodException {
        Method method = TestController.class.getDeclaredMethod(methodName);
        return new HandlerMethod(new TestController(), method);
    }

    static class TestController {
        @RateLimit(type = "login")
        public void login() {
        }

        @RateLimit(type = "general")
        public void general() {
        }
    }
}
