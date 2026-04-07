package com.membership.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SwaggerConfig {

    @Bean
    public OpenAPI openAPI() {
        String description = """
                ## 사용 시나리오

                ### 1. 회원가입 및 로그인
                ```
                POST /api/v1/auth/signup     → 회원가입
                POST /api/v1/auth/login      → 로그인 (accessToken 발급, refreshToken은 Cookie)
                GET  /api/v1/members/me      → 내 프로필 조회 (Authorization: Bearer {accessToken})
                ```

                ### 2. 토큰 만료 처리
                ```
                Access Token 만료(15분) → 401 에러
                POST /api/v1/auth/reissue    → 새 토큰 발급 (Cookie의 refreshToken 자동 사용)
                ```

                ### 3. 관리자 기능
                ```
                # 기본 관리
                GET  /api/v1/admin/members                     → 회원 목록 (MEMBER_READ)
                GET  /api/v1/admin/members/{id}/sensitive      → 민감정보 조회 (MEMBER_SENSITIVE_READ)
                PATCH /api/v1/admin/members/{id}/status        → 상태 변경 (MEMBER_STATUS_CHANGE)

                # 운영 관리
                PATCH /api/v1/admin/members/{id}/role                 → 역할 변경 (MEMBER_ROLE_CHANGE)
                POST  /api/v1/admin/members/{id}/force-logout         → 강제 로그아웃 (MEMBER_SESSION_MANAGE)
                POST  /api/v1/admin/members/{id}/unlock               → 잠금 해제 (MEMBER_STATUS_CHANGE)
                GET   /api/v1/admin/members/{id}/sessions             → 활성 세션 조회 (MEMBER_SESSION_MANAGE)
                GET   /api/v1/admin/audit-logs                        → 감사 로그 검색 (AUDIT_LOG_READ)
                ```

                ### 4. 로그아웃
                ```
                POST /api/v1/auth/logout      → 현재 기기만 로그아웃
                POST /api/v1/auth/logout-all  → 모든 기기 로그아웃
                ```

                ---

                ## 에러 코드
                - **401**: COMMON_002, AUTH_001 ~ AUTH_007
                - **403**: COMMON_003
                - **404**: MEMBER_005
                - **409**: MEMBER_001, MEMBER_002, MEMBER_010
                - **429**: COMMON_004

                ## Rate Limit
                - 회원가입: 5회/분
                - 로그인: 10회/분
                - 일반 API: 60회/분

                ## 토큰
                - Access Token: 15분, Refresh Token: 7일
                """;

        return new OpenAPI()
                .info(new Info()
                        .title("회원 서비스 API")
                        .version("v1.0.0")
                        .description(description)
                        .contact(new Contact()
                                .name("Member Service Team")
                                .email("support@membership.com")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
                .components(new Components().addSecuritySchemes(
                        "bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("JWT Access Token을 입력하세요. 'Bearer ' 접두사는 자동으로 추가됩니다.")
                ));
    }
}
