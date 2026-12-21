package com.javaboard.domain.board;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReplyPathTest {

    @Test
    void repliesGoUnderTheirParentInTheOrderTheyWereWritten() {
        assertThat(ReplyPath.nextChild("", List.of(""))).hasValue("00");
        assertThat(ReplyPath.nextChild("", List.of("", "00", "0000", "01"))).hasValue("02");
        assertThat(ReplyPath.nextChild("00", List.of("", "00", "0000", "01"))).hasValue("0001");
        assertThat(ReplyPath.nextChild("", List.of("", "09"))).hasValue("0a");
        assertThat(ReplyPath.nextChild("", List.of("", "0z"))).hasValue("10");
        // Plain string order is the thread order.
        assertThat(List.of("01", "", "0000", "00", "0001").stream().sorted().toList())
                .containsExactly("", "00", "0000", "0001", "01");
        assertThat(ReplyPath.depth("0000")).isEqualTo(2);
    }

    @Test
    void depthAndRepliesPerPostAreLimited() {
        assertThat(ReplyPath.nextChild("00".repeat(ReplyPath.MAX_DEPTH), List.of())).isEmpty();
        assertThat(ReplyPath.nextChild("00".repeat(ReplyPath.MAX_DEPTH - 1), List.of())).isPresent();
        assertThat(ReplyPath.nextChild("", List.of("zz"))).isEmpty();
    }

    @Test
    void aSegmentIsTwoBase36Characters() {
        assertThat(ReplyPath.segment(0)).isEqualTo("00");
        assertThat(ReplyPath.segment(35)).isEqualTo("0z");
        assertThat(ReplyPath.segment(37)).isEqualTo("11");
        assertThat(ReplyPath.segment(ReplyPath.MAX_CHILDREN - 1)).isEqualTo("zz");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ReplyPath.segment(ReplyPath.MAX_CHILDREN))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
