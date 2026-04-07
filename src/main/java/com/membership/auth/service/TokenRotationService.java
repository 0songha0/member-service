package com.membership.auth.service;

import java.util.Collections;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
public class TokenRotationService {

    private static final String GET_AND_DELETE_SCRIPT = """
            local key = KEYS[1]
            if redis.call('EXISTS', key) == 1 then
                local value = redis.call('GET', key)
                redis.call('DEL', key)
                return value
            else
                return nil
            end
            """;

    private final StringRedisTemplate stringRedisTemplate;
    private final DefaultRedisScript<String> getAndDeleteScript;

    public TokenRotationService(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.getAndDeleteScript = new DefaultRedisScript<>(GET_AND_DELETE_SCRIPT, String.class);
    }

    public String getAndDeleteRefreshToken(String jti) {
        return stringRedisTemplate.execute(getAndDeleteScript, Collections.singletonList("refresh:" + jti));
    }
}
