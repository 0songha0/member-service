package com.membership.auth.service;

import com.membership.common.util.EmailNormalizer;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class LoginAttemptService {

    private static final String KEY_PREFIX = "login_attempt:";
    private static final long BLOCK_THRESHOLD = 5L;

    private final StringRedisTemplate stringRedisTemplate;
    private final Duration lockDuration;

    public LoginAttemptService(
            StringRedisTemplate stringRedisTemplate,
            @Value("${member.lock-duration-minutes}") long lockDurationMinutes
    ) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.lockDuration = Duration.ofMinutes(lockDurationMinutes);
    }

    public long increaseFailCount(String email) {
        String key = key(email);
        Long count = stringRedisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            stringRedisTemplate.expire(key, lockDuration);
        }
        return count == null ? 0L : count;
    }

    public long getFailCount(String email) {
        String value = stringRedisTemplate.opsForValue().get(key(email));
        return value == null ? 0L : Long.parseLong(value);
    }

    public boolean isBlocked(String email) {
        return getFailCount(email) > BLOCK_THRESHOLD;
    }

    public void resetFailCount(String email) {
        stringRedisTemplate.delete(key(email));
    }

    private String key(String email) {
        return KEY_PREFIX + EmailNormalizer.normalize(email);
    }
}
