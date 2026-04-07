package com.membership.member.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class MemberCacheService {

    private static final String CACHE_PREFIX = "member:";
    private static final Duration CACHE_TTL = Duration.ofMinutes(10);

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    public MemberCacheService(StringRedisTemplate stringRedisTemplate, ObjectMapper objectMapper) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
    }

    public Optional<MemberCacheData> get(Long memberId) {
        String json = stringRedisTemplate.opsForValue().get(CACHE_PREFIX + memberId);
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, MemberCacheData.class));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to deserialize member cache", exception);
        }
    }

    public void put(Long memberId, MemberCacheData data) {
        try {
            stringRedisTemplate.opsForValue().set(
                    CACHE_PREFIX + memberId,
                    objectMapper.writeValueAsString(data),
                    CACHE_TTL
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize member cache", exception);
        }
    }

    public void evict(Long memberId) {
        stringRedisTemplate.delete(CACHE_PREFIX + memberId);
    }

    public record MemberCacheData(
            Long memberId,
            String nickname,
            String role,
            String status,
            LocalDateTime createdAt
    ) {
    }
}
