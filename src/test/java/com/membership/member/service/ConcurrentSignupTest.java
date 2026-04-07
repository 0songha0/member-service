package com.membership.member.service;

import com.membership.auth.dto.SignupRequest;
import com.membership.auth.dto.SignupResponse;
import com.membership.common.exception.BusinessException;
import com.membership.common.exception.ErrorCode;
import com.membership.member.domain.repository.MemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 동시 가입 시도 시 데이터 정합성 검증 테스트
 * 요구사항: "동시 가입 시도 시의 데이터 정합성 검증"
 */
@SpringBootTest
@ActiveProfiles("test")
class ConcurrentSignupTest {

    @Autowired
    private MemberService memberService;

    @Autowired
    private MemberRepository memberRepository;

    @AfterEach
    void tearDown() {
        memberRepository.deleteAll();
    }

    @Test
    @DisplayName("동일 이메일로 동시 가입 시도 시 한 명만 성공해야 한다")
    void 동일_이메일_동시_가입_데이터_정합성() throws InterruptedException {
        // Given
        int threadCount = 10;
        String duplicateEmail = "duplicate@example.com";
        ExecutorService executorService = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        // When: 동시에 같은 이메일로 가입 시도
        for (int i = 0; i < threadCount; i++) {
            final int index = i;
            executorService.submit(() -> {
                try {
                    SignupRequest request = new SignupRequest(
                            duplicateEmail,
                            "Password1!",
                            "user" + index,
                            "테스트" + index,
                            "0101234567" + index,
                            LocalDate.of(1990, 1, 1)
                    );

                    memberService.signup(request);
                    successCount.incrementAndGet();
                } catch (BusinessException e) {
                    if (e.getErrorCode() == ErrorCode.MEMBER_001) {
                        failCount.incrementAndGet();
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        executorService.shutdown();

        // Then: 1명만 성공, 나머지는 중복 에러
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(failCount.get()).isEqualTo(threadCount - 1);
        assertThat(memberRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("동일 전화번호로 동시 가입 시도 시 한 명만 성공해야 한다")
    void 동일_전화번호_동시_가입_데이터_정합성() throws InterruptedException {
        // Given
        int threadCount = 10;
        String duplicatePhone = "01012345678";
        ExecutorService executorService = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        // When: 동시에 같은 전화번호로 가입 시도
        for (int i = 0; i < threadCount; i++) {
            final int index = i;
            executorService.submit(() -> {
                try {
                    SignupRequest request = new SignupRequest(
                            "user" + index + "@example.com",
                            "Password1!",
                            "user" + index,
                            "테스트" + index,
                            duplicatePhone,
                            LocalDate.of(1990, 1, 1)
                    );

                    memberService.signup(request);
                    successCount.incrementAndGet();
                } catch (BusinessException e) {
                    if (e.getErrorCode() == ErrorCode.MEMBER_010) {
                        failCount.incrementAndGet();
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        executorService.shutdown();

        // Then: 1명만 성공, 나머지는 중복 에러
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(failCount.get()).isEqualTo(threadCount - 1);
        assertThat(memberRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("동일 닉네임으로 동시 가입 시도 시 한 명만 성공해야 한다")
    void 동일_닉네임_동시_가입_데이터_정합성() throws InterruptedException {
        // Given
        int threadCount = 10;
        String duplicateNickname = "duplicateUser";
        ExecutorService executorService = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);
        AtomicInteger otherErrorCount = new AtomicInteger(0);

        // When: 동시에 같은 닉네임으로 가입 시도
        for (int i = 0; i < threadCount; i++) {
            final int index = i;
            executorService.submit(() -> {
                try {
                    SignupRequest request = new SignupRequest(
                            "user" + index + "@example.com",
                            "Password1!",
                            duplicateNickname,
                            "테스트" + index,
                            "0101234567" + index,
                            LocalDate.of(1990, 1, 1)
                    );

                    memberService.signup(request);
                    successCount.incrementAndGet();
                } catch (BusinessException e) {
                    if (e.getErrorCode() == ErrorCode.MEMBER_002) {
                        failCount.incrementAndGet();
                    } else {
                        otherErrorCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    otherErrorCount.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        executorService.shutdown();

        // Then: 1명만 성공, 나머지는 중복 에러
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(failCount.get() + otherErrorCount.get()).isEqualTo(threadCount - 1);
        assertThat(memberRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("대량 동시 가입 요청 처리 - 100건")
    void 대량_동시_가입_처리() throws InterruptedException {
        // Given
        int threadCount = 100;
        ExecutorService executorService = Executors.newFixedThreadPool(20);
        CountDownLatch latch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        long startTime = System.currentTimeMillis();

        // When: 100명이 동시에 가입 시도 (각각 다른 정보)
        for (int i = 0; i < threadCount; i++) {
            final int index = i;
            executorService.submit(() -> {
                try {
                    SignupRequest request = new SignupRequest(
                            "user" + index + "@example.com",
                            "Password1!",
                            "user" + index,
                            "테스트" + index,
                            "010" + String.format("%08d", index),
                            LocalDate.of(1990, 1, 1)
                    );

                    memberService.signup(request);
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failCount.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        executorService.shutdown();

        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;
        double tps = (threadCount * 1000.0) / duration;

        // Then: 모두 성공해야 함
        assertThat(successCount.get()).isEqualTo(threadCount);
        assertThat(failCount.get()).isEqualTo(0);
        assertThat(memberRepository.count()).isEqualTo(threadCount);
    }
}
