package com.membership.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.membership.member.domain.enums.MemberRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * JWT 제공자 검증
 */
class JwtProviderTest {

    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        jwtProvider = new JwtProvider();
        ReflectionTestUtils.setField(jwtProvider, "secret", "test-jwt-secret-key-must-be-at-least-256-bits-long-123456");
        ReflectionTestUtils.setField(jwtProvider, "accessTokenExpiry", 900L);
        ReflectionTestUtils.setField(jwtProvider, "refreshTokenExpiry", 604800L);
        jwtProvider.init();
    }

    @Test
    void createsAndParsesAccessToken() {
        String token = jwtProvider.createAccessToken(1L, MemberRole.ADMIN);

        assertThat(jwtProvider.validateToken(token)).isTrue();
        assertThat(jwtProvider.getUserId(token)).isEqualTo(1L);
        assertThat(jwtProvider.getRole(token)).isEqualTo(MemberRole.ADMIN);
        assertThat(jwtProvider.getTokenType(token)).isEqualTo("access");
        assertThat(jwtProvider.getExpiration(token)).isNotNull();
    }

    @Test
    void createsRefreshTokenWithJti() {
        String token = jwtProvider.createRefreshToken(2L);

        assertThat(jwtProvider.validateToken(token)).isTrue();
        assertThat(jwtProvider.getUserId(token)).isEqualTo(2L);
        assertThat(jwtProvider.getTokenType(token)).isEqualTo("refresh");
        assertThat(jwtProvider.getJti(token)).isNotBlank();
    }
}
