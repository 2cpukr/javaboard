package com.javaboard.service.block;

import com.javaboard.dto.block.IpBlockAdminView;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class IpBlockReasonsTest {

    private final IpBlockReasons reasons = new IpBlockReasons(List.of(new Record()));

    @Test
    void theOnesAlwaysThereComeBeforeTheOnesWrittenTheMostUsedFirst() {
        assertThat(reasons.of(List.of())).isEqualTo(IpBlockReasons.ALWAYS);
        assertThat(reasons.of(blocks("VPN", "google data center", " google data center ", "수집 봇", null, " ", "저절로", "가".repeat(31))))
                .containsExactly("데이터센터", "수집 봇", "공격 시도", "광고 글", "google data center", "VPN");
    }

    @Test
    void onlySoManyWrittenOnesAreOffered() {
        assertThat(reasons.of(blocks("1", "2", "3", "4", "5", "6", "7", "8")))
                .hasSize(IpBlockReasons.ALWAYS.size() + IpBlockReasons.MAX_WRITTEN).endsWith("6");
    }

    private static List<IpBlockAdminView> blocks(String... reasons) {
        return Arrays.stream(reasons).map(reason -> new IpBlockAdminView(1L, "192.0.2.0/24", "192.0.2.0", "192.0.2.255", 256,
                reason, null, true, false, "")).toList();
    }

    private record Record() implements RecordedAddress {
        @Override
        public String menu() {
            return "record";
        }

        @Override
        public Optional<String> address(long id) {
            return Optional.empty();
        }

        @Override
        public String reason(long id) {
            return "저절로";
        }

        @Override
        public List<String> reasons() {
            return List.of("저절로");
        }
    }
}
