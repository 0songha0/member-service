package com.membership.auth.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.membership.common.security.JwtProvider;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class SessionManagementService {

    private final StringRedisTemplate stringRedisTemplate;
    private final JwtProvider jwtProvider;
    private final ObjectMapper objectMapper;
    private final long refreshTokenExpiry;

    public SessionManagementService(
            StringRedisTemplate stringRedisTemplate,
            JwtProvider jwtProvider,
            ObjectMapper objectMapper,
            @Value("${jwt.refresh-token-expiry}") long refreshTokenExpiry
    ) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.jwtProvider = jwtProvider;
        this.objectMapper = objectMapper;
        this.refreshTokenExpiry = refreshTokenExpiry;
    }

    /**
     * refresh token Redis 저장 담당
     * session Set TTL 동기화 처리 포함
     */
    public void saveRefreshToken(String refreshToken, Long userId) {
        String jti = jwtProvider.getJti(refreshToken);
        RefreshTokenMetadata metadata = new RefreshTokenMetadata(
                userId,
                jwtProvider.getExpiration(refreshToken).toInstant().atOffset(ZoneOffset.UTC).toString()
        );
        try {
            stringRedisTemplate.opsForValue().set(
                    refreshKey(jti),
                    objectMapper.writeValueAsString(metadata),
                    Duration.ofSeconds(refreshTokenExpiry)
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize refresh token metadata", exception);
        }
        stringRedisTemplate.opsForSet().add(userSessionsKey(userId), jti);
        stringRedisTemplate.expire(userSessionsKey(userId), Duration.ofSeconds(refreshTokenExpiry));
    }

    public void deleteRefreshToken(String jti, Long userId) {
        stringRedisTemplate.delete(refreshKey(jti));
        stringRedisTemplate.opsForSet().remove(userSessionsKey(userId), jti);
    }

    /** refresh key 선삭제 이후 Set 정리용 */
    public void removeSessionReference(String jti, Long userId) {
        stringRedisTemplate.opsForSet().remove(userSessionsKey(userId), jti);
    }

    /**
     * 전체 세션 폐기 공통 처리
     * 반환값은 실제 삭제된 refresh key 개수
     */
    public long revokeAllSessions(Long userId) {
        Set<String> sessionIds = stringRedisTemplate.opsForSet().members(userSessionsKey(userId));
        if (sessionIds == null || sessionIds.isEmpty()) {
            stringRedisTemplate.delete(userSessionsKey(userId));
            return 0L;
        }

        long revokedSessionCount = 0L;
        for (String jti : sessionIds) {
            Boolean deleted = stringRedisTemplate.delete(refreshKey(jti));
            if (Boolean.TRUE.equals(deleted)) {
                revokedSessionCount++;
            }
        }
        stringRedisTemplate.delete(userSessionsKey(userId));
        return revokedSessionCount;
    }

    public Set<String> getUserSessions(Long userId) {
        Set<String> sessionIds = stringRedisTemplate.opsForSet().members(userSessionsKey(userId));
        return sessionIds != null ? sessionIds : Set.of();
    }

    /** 세션 목록 조회용 메타데이터 반환 */
    public RefreshTokenMetadata getSessionMetadata(String jti) {
        String metadataJson = stringRedisTemplate.opsForValue().get(refreshKey(jti));
        if (metadataJson == null) {
            return null;
        }
        return deserializeMetadata(metadataJson);
    }

    public RefreshTokenMetadata deserializeMetadata(String metadataJson) {
        try {
            return objectMapper.readValue(metadataJson, RefreshTokenMetadata.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to deserialize refresh token metadata", exception);
        }
    }

    public String refreshKey(String jti) {
        return "refresh:" + jti;
    }

    /** 회원별 세션 Set 키 생성용 */
    public String userSessionsKey(Long userId) {
        return "user_sessions:" + userId;
    }

    /** 세션 조회와 재발급에 공통 사용되는 최소 메타데이터 */
    public record RefreshTokenMetadata(Long userId, String expiresAt) {
    }
}
