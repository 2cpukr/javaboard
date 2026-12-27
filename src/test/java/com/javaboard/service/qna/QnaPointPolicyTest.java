package com.javaboard.service.qna;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The point policy's sentence on the Q&A fee follows the boards' setting. */
class QnaPointPolicyTest {

    @Test
    void theFeeIsTheBoardsSetting() {
        assertThat(QnaPointPolicy.line(List.of(10, 10)))
                .contains("Q&A 채택 포인트는 수수료 10%를 빼고 지급합니다. 회원끼리 포인트를 임의로 옮기는 것을 막기 위한 것입니다.");
        assertThat(QnaPointPolicy.line(List.of(20, 0, 10))).get().asString()
                .startsWith("Q&A 채택 포인트는 게시판에 따라 수수료 0~20%를 빼고 지급합니다.");
    }

    @Test
    void withoutAFeeOrABoardNothingIsSaid() {
        assertThat(QnaPointPolicy.line(List.of(0, 0))).isEmpty();
        assertThat(QnaPointPolicy.line(List.of())).isEmpty();
    }
}
