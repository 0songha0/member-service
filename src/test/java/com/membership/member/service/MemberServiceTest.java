package com.membership.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.membership.auth.dto.SignupRequest;
import com.membership.auth.dto.SignupResponse;
import com.membership.auth.domain.repository.LoginHistoryRepository;
import com.membership.auth.service.SessionManagementService;
import com.membership.common.exception.BusinessException;
import com.membership.common.exception.ErrorCode;
import com.membership.member.domain.entity.Member;
import com.membership.member.domain.entity.MemberPrivacy;
import com.membership.member.domain.enums.MemberRole;
import com.membership.member.domain.enums.MemberStatus;
import com.membership.member.domain.repository.MemberPrivacyRepository;
import com.membership.member.domain.repository.MemberRepository;
import com.membership.member.dto.MemberProfileResponse;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 회원 서비스 검증
 */
@ExtendWith(MockitoExtension.class)
class MemberServiceTest {

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private MemberPrivacyRepository memberPrivacyRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private LoginHistoryRepository loginHistoryRepository;

    @Mock
    private SessionManagementService sessionManagementService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private MemberCacheService memberCacheService;

    @Mock
    private EntityManager entityManager;

    private MemberService memberService;

    @BeforeEach
    void setUp() {
        memberService = new MemberService(
                memberRepository,
                memberPrivacyRepository,
                loginHistoryRepository,
                passwordEncoder,
                sessionManagementService,
                eventPublisher,
                memberCacheService,
                entityManager
        );
    }

    @Test
    void signupNormalizesEmailAndMasksResponse() {
        SignupRequest request = new SignupRequest(
                " User@Example.com ",
                "Password1!",
                "홍길동",
                "홍길동",
                "01012345678",
                LocalDate.of(1990, 1, 15)
        );

        when(memberRepository.existsByEmail("user@example.com")).thenReturn(false);
        when(memberRepository.existsByNickname("홍길동")).thenReturn(false);
        when(passwordEncoder.encode("Password1!")).thenReturn("encoded-password");
        when(memberRepository.saveAndFlush(any(Member.class))).thenAnswer(invocation -> {
            Member member = invocation.getArgument(0);
            ReflectionTestUtils.setField(member, "id", 1L);
            return member;
        });

        SignupResponse response = memberService.signup(request);

        assertThat(response.memberId()).isEqualTo(1L);
        assertThat(response.email()).isEqualTo("us***@example.com");
        assertThat(response.nickname()).isEqualTo("홍길동");
    }

    @Test
    void getMyProfileMasksSensitiveFields() {
        Member member = new Member();
        ReflectionTestUtils.setField(member, "id", 1L);
        ReflectionTestUtils.setField(member, "createdAt", LocalDateTime.of(2024, 1, 15, 10, 30));
        member.setEmail("user@example.com");
        member.setNickname("홍길동");
        member.setRole(MemberRole.USER);
        member.setStatus(MemberStatus.ACTIVE);

        MemberPrivacy privacy = new MemberPrivacy();
        privacy.setName("홍길동");
        privacy.setPhone("01012345678");
        privacy.setBirthDate("1990-01-15");
        member.setPrivacy(privacy);

        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

        MemberProfileResponse response = memberService.getMyProfile(1L);

        assertThat(response.email()).isEqualTo("us***@example.com");
        assertThat(response.name()).isEqualTo("홍**");
        assertThat(response.phone()).isEqualTo("010-****-5678");
        assertThat(response.birthDate()).isEqualTo("1990-**-**");
        assertThat(response.role()).isEqualTo("USER");
        assertThat(response.status()).isEqualTo("ACTIVE");
    }

    @Test
    void signupThrowsConflictWhenEmailAlreadyExists() {
        SignupRequest request = new SignupRequest(
                "user@example.com",
                "Password1!",
                "홍길동",
                "홍길동",
                "01012345678",
                LocalDate.of(1990, 1, 15)
        );
        when(memberRepository.existsByEmail("user@example.com")).thenReturn(true);

        assertThatThrownBy(() -> memberService.signup(request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MEMBER_001);
    }

    @Test
    void updateNicknameEvictsMemberCache() {
        Member member = new Member();
        ReflectionTestUtils.setField(member, "id", 1L);
        member.setNickname("oldNick");
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(memberRepository.existsByNickname("newNick")).thenReturn(false);

        memberService.updateNickname(1L, new com.membership.member.dto.UpdateNicknameRequest("newNick"));

        verify(memberCacheService).evict(1L);
        assertThat(member.getNickname()).isEqualTo("newNick");
    }
}
