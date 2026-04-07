package com.membership.common.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.membership.common.model.ApiResponse;
import com.membership.common.security.JwtProvider;
import com.membership.common.util.IpUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
/**
 * @RateLimit 엔드포인트 차단 처리 담당
 * 일반 API는 회원 기준, 비인증 진입점은 IP 기준 식별 처리
 */
public class RateLimitInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(RateLimitInterceptor.class);

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final JwtProvider jwtProvider;
    private final int loginLimit;
    private final int signupLimit;
    private final int generalLimit;

    public RateLimitInterceptor(
            StringRedisTemplate stringRedisTemplate,
            ObjectMapper objectMapper,
            JwtProvider jwtProvider,
            @Value("${rate-limit.login}") int loginLimit,
            @Value("${rate-limit.signup}") int signupLimit,
            @Value("${rate-limit.general}") int generalLimit
    ) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
        this.jwtProvider = jwtProvider;
        this.loginLimit = loginLimit;
        this.signupLimit = signupLimit;
        this.generalLimit = generalLimit;
    }

    @Override
    /** Redis 장애 시 차단 우선 처리 */
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        RateLimit rateLimit = handlerMethod.getMethodAnnotation(RateLimit.class);
        if (rateLimit == null) {
            return true;
        }

        String type = rateLimit.type();
        int limit = rateLimit.limit() > 0 ? rateLimit.limit() : resolveLimit(type);
        String identifier = resolveIdentifier(type, request);
        String key = "rate:" + type + ":" + identifier;

        Long count = stringRedisTemplate.opsForValue().increment(key);
        if (count == null) {
            log.error("Rate limit Redis increment returned null. type={}, identifier={}", type, identifier);
            writeRateLimitExceeded(response);
            return false;
        }

        if (count != null && count == 1L) {
            stringRedisTemplate.expire(key, Duration.ofMinutes(1));
        }

        if (count > limit) {
            writeRateLimitExceeded(response);
            return false;
        }

        return true;
    }

    /** 타입별 기본 한도 결정용 */
    private int resolveLimit(String type) {
        return switch (type) {
            case "login" -> loginLimit;
            case "signup" -> signupLimit;
            default -> generalLimit;
        };
    }

    /** rate limit 식별자 결정용 */
    private String resolveIdentifier(String type, HttpServletRequest request) {
        if ("general".equals(type)) {
            String authorization = request.getHeader("Authorization");
            if (authorization != null && authorization.startsWith("Bearer ")) {
                String token = authorization.substring(7);
                if (jwtProvider.validateToken(token)) {
                    Long userId = jwtProvider.getUserId(token);
                    if (userId != null) {
                        return "user:" + userId;
                    }
                }
            }
        }
        return "ip:" + IpUtils.getClientIp(request);
    }

    /** 인터셉터 단계 429 JSON 응답 작성용 */
    private void writeRateLimitExceeded(HttpServletResponse response) throws IOException {
        response.setStatus(429);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json; charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(
                ApiResponse.error("COMMON_004", "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.")
        ));
    }
}
