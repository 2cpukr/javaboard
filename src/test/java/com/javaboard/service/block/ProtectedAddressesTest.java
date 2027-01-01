package com.javaboard.service.block;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class ProtectedAddressesTest {

    @Test
    void aLineIsAnAddressWithOrWithoutAReason() {
        assertThat(stored("127.0.0.1\n115.71.3.0/24")).isEqualTo("127.0.0.1\n115.71.3.0/24");
        assertThat(stored(" 115.71.3.9 / 24   사무실 2층 \n\n203.0.113.7\t우리 집 24시간"))
                .isEqualTo("115.71.3.0/24 # 사무실 2층\n203.0.113.7 # 우리 집 24시간");
        assertThat(stored("203.0.113.7 집\n203.0.113.7/32 회사")).isEqualTo("203.0.113.7 # 집");
        assertThat(stored("203.0.113.7 # 집\n203.0.113.8#회사 #2\n203.0.113.9 #"))
                .isEqualTo("203.0.113.7 # 집\n203.0.113.8 # 회사 #2\n203.0.113.9");
        assertThat(stored("255.255.255.255/32 " + "가".repeat(50))).endsWith("가");
    }

    /** What would protect less than was meant is refused, not kept as a reason. */
    @ParameterizedTest
    @ValueSource(strings = {"사무실", "사무실 203.0.113.7", "203.0.113.7사무실", "203.0.113.0 /24사무실", "203.0.113.0 /99 사무실",
            "203.0.113.0/", "203.0.113.0 /", "203.0.113.7 # 203.0.113.8", "203.0.113.7 203.0.113.8", "203.0.113.0 ~ 203.0.113.9", "203.0.113.999 사무실"})
    void aMistypedLineIsRefused(String line) {
        assertThat(ProtectedAddresses.parse("127.0.0.1\n" + line)).isEmpty();
    }

    @Test
    void aLongReasonIsRefused() {
        assertThat(ProtectedAddresses.parse("203.0.113.7 " + "가".repeat(51))).isEmpty();
    }

    private static String stored(String typed) {
        return ProtectedAddresses.parse(typed).map(ProtectedAddresses::join).orElseThrow();
    }
}
