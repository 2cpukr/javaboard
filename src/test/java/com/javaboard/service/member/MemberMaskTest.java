package com.javaboard.service.member;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MemberMaskTest {

    @Test
    void whatStaysOfAPurgedUsernameTellsNeitherItsLengthNorMostOfAShortOne() {
        assertThat(MemberMask.purgedUsername("abcd")).isEqualTo("a***");
        assertThat(MemberMask.purgedUsername("admin")).isEqualTo("ad***");
        assertThat(MemberMask.purgedUsername("a-very-long-username")).isEqualTo("a-***");
    }

    @Test
    void aTimeIsMaskedWhole() {
        assertThat(MemberMask.time("2027-01-02 07:12:33")).isEqualTo("****-**-** **:**:**");
        assertThat(MemberMask.time(null)).isNull();
    }
}
