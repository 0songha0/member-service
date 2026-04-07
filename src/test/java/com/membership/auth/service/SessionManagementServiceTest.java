package com.membership.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.membership.common.security.JwtProvider;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 세션 관리 서비스 검증
 */
@ExtendWith(MockitoExtension.class)
class SessionManagementServiceTest {

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private JwtProvider jwtProvider;

    @Mock
    private SetOperations<String, String> setOperations;

    private SessionManagementService sessionManagementService;

    @BeforeEach
    void setUp() {
        sessionManagementService = new SessionManagementService(
                stringRedisTemplate,
                jwtProvider,
                new ObjectMapper(),
                604800L
        );
        when(stringRedisTemplate.opsForSet()).thenReturn(setOperations);
    }

    @Test
    void revokeAllSessionsCountsOnlySuccessfulDeletesAndClearsSet() {
        when(setOperations.members("user_sessions:1")).thenReturn(Set.of("jti-1", "jti-2"));
        when(stringRedisTemplate.delete("refresh:jti-1")).thenReturn(true);
        when(stringRedisTemplate.delete("refresh:jti-2")).thenReturn(false);

        long revoked = sessionManagementService.revokeAllSessions(1L);

        assertThat(revoked).isEqualTo(1L);
        verify(stringRedisTemplate).delete("user_sessions:1");
    }
}
