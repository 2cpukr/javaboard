package com.javaboard.service.block;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** IPv4 addresses and ranges as administrators type them, and which client addresses they hold. */
class IpRangeTest {

    private static IpRange range(String text) {
        return IpRange.parse(text).orElseThrow();
    }

    @Test
    void aRangeOverlapsOneThatHoldsPartOfIt() {
        assertThat(range("203.0.113.0/24").overlaps(range("203.0.113.7"))).isTrue();
        assertThat(range("203.0.113.7").overlaps(range("203.0.0.0/16"))).isTrue();
        assertThat(range("203.0.113.0/25").overlaps(range("203.0.113.128/25"))).isFalse();
        assertThat(range("203.0.113.7").text()).isEqualTo("203.0.113.7");
        assertThat(range("203.0.113.7/24").text()).isEqualTo("203.0.113.0/24");
    }

    @Test
    void aPrefixMakesARangeFromItsFirstAddressAndNoPrefixIsOneAddress() {
        var wide = range("192.168.1.1/24");
        assertThat(wide).hasToString("192.168.1.0/24");
        assertThat(wide.first()).isEqualTo("192.168.1.0");
        assertThat(wide.last()).isEqualTo("192.168.1.255");
        assertThat(wide.size()).isEqualTo(256);
        assertThat(range(" 192.168.1.1 / 24 ")).isEqualTo(wide);

        var one = range("192.168.1.1/32");
        assertThat(one).hasToString("192.168.1.1/32").isEqualTo(range("192.168.1.1"));
        assertThat(one.size()).isEqualTo(1);
        assertThat(range("10.20.30.40/8")).hasToString("10.0.0.0/8");
        assertThat(range("172.16.5.4/12")).hasToString("172.16.0.0/12");
        assertThat(range("172.16.5.4/12").last()).isEqualTo("172.31.255.255");
    }

    @Test
    void rangesHoldOnlyTheirAddresses() {
        var wide = range("192.168.1.1/24");
        assertThat(wide.contains("192.168.1.0")).isTrue();
        assertThat(wide.contains("192.168.1.255")).isTrue();
        assertThat(wide.contains("192.168.2.0")).isFalse();
        assertThat(wide.contains("::ffff:192.168.1.77")).as("IPv4-mapped IPv6").isTrue();
        assertThat(wide.contains("0:0:0:0:0:0:0:1")).isFalse();
        assertThat(wide.contains((String) null)).isFalse();
        var one = range("192.168.1.1");
        assertThat(one.contains("192.168.1.1")).isTrue();
        assertThat(one.contains("192.168.1.2")).isFalse();
        assertThat(range("255.255.255.255").contains("255.255.255.255")).isTrue();
    }

    @Test
    void anythingElseIsRefused() {
        for (var invalid : new String[]{"", "192.168.1", "192.168.1.256", "192.168.1.1/7", "192.168.1.1/33",
                "192.168.1.1/", "a.b.c.d", "::1", "2001:db8::/32", "192.168.1.1/24/8", "1.2.3.4 5", "1.2.3.4/0"}) {
            assertThat(IpRange.parse(invalid)).as(invalid).isEmpty();
        }
        assertThat(IpRange.parse(null)).isEmpty();
        assertThat(IpRange.address("192.168.1.0/24")).as("a range is not a client address").isEmpty();
    }
}
