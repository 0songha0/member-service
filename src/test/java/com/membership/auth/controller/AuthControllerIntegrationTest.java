package com.membership.auth.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.membership.IntegrationTestBase;
import com.membership.auth.dto.SignupResponse;
import com.membership.auth.service.AuthService;
import com.membership.member.service.MemberService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 인증 컨트롤러 통합 검증
 */
class AuthControllerIntegrationTest extends IntegrationTestBase {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private MemberService memberService;

    @MockBean
    private AuthService authService;

    @MockBean
    private StringRedisTemplate stringRedisTemplate;

    @MockBean
    private ValueOperations<String, String> valueOperations;

    @BeforeEach
    void setUp() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(any())).thenReturn(1L);
    }

    @Test
    void signupReturnsCreated() throws Exception {
        when(memberService.signup(any())).thenReturn(new SignupResponse(1L, "us***@example.com", "tester"));

        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "user@example.com",
                                  "password": "Password1!",
                                  "nickname": "tester",
                                  "name": "테스터",
                                  "phone": "01012345678",
                                  "birthDate": "1990-01-15"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.memberId").value(1));
    }

    @Test
    void signupReturnsTooManyRequestsWhenRateLimitExceeded() throws Exception {
        when(valueOperations.increment(eq("rate:signup:ip:127.0.0.1"))).thenReturn(6L);

        mockMvc.perform(post("/api/v1/auth/signup")
                        .with(request -> {
                            request.setRemoteAddr("127.0.0.1");
                            return request;
                        })
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "user@example.com",
                                  "password": "Password1!",
                                  "nickname": "tester",
                                  "name": "테스터",
                                  "phone": "01012345678",
                                  "birthDate": "1990-01-15"
                                }
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("COMMON_004"));

        verify(memberService, never()).signup(any());
    }
}
