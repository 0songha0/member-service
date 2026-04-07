package com.membership.common.encryption;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 마스킹 유틸리티 검증
 */
class MaskingUtilTest {

    @Test
    void maskNameKeepsFirstCharacterOnly() {
        assertThat(MaskingUtil.maskName("홍길동")).isEqualTo("홍**");
    }

    @Test
    void maskPhoneMasksMiddleDigits() {
        assertThat(MaskingUtil.maskPhone("01012345678")).isEqualTo("010-****-5678");
    }

    @Test
    void maskEmailKeepsFirstTwoCharactersOfLocalPart() {
        assertThat(MaskingUtil.maskEmail("hongildong@example.com")).isEqualTo("ho***@example.com");
    }

    @Test
    void maskBirthDateKeepsOnlyYear() {
        assertThat(MaskingUtil.maskBirthDate("1990-01-15")).isEqualTo("1990-**-**");
    }

    @Test
    void returnsNullWhenInputIsNull() {
        assertThat(MaskingUtil.maskName(null)).isNull();
        assertThat(MaskingUtil.maskPhone(null)).isNull();
        assertThat(MaskingUtil.maskEmail(null)).isNull();
        assertThat(MaskingUtil.maskBirthDate(null)).isNull();
    }
}
