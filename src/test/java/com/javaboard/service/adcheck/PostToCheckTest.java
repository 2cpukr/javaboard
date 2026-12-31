package com.javaboard.service.adcheck;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What an AI is sent of a post: contacts only marked, a long post as its start and end. */
class PostToCheckTest {

    private static String question(String text, String... links) {
        return new PostToCheck("자유", "제목", text, List.of(links)).question();
    }

    @Test
    void contactsAreOnlyMarked() {
        for (var phone : new String[]{"010-1234-5678", "010 1234 5678", "01012345678", "+82-10-1234-5678", "02-123-4567", "(031) 123-4567", "1588-1234"}) {
            assertThat(question("문의 " + phone + " 주세요")).as(phone).contains("(전화번호)").doesNotContain("4567", "5678", "1588");
        }
        assertThat(question("a.b+c@mail.example.co.kr로")).contains("(이메일)").doesNotContain("a.b", "example");
    }

    @Test
    void numbersOfOtherThingsStay() {
        var text = "RTX 4090 1,234,567원, 2026-12-30, 모델 WD-1000-2000, 192.168.1.132";
        assertThat(question(text)).contains(text);
    }

    @Test
    void aLongPostIsItsStartAndItsEnd() {
        var question = question("처음" + "가".repeat(PostToCheck.START) + "빠질곳" + "나".repeat(PostToCheck.END) + "끝링크");
        assertThat(question).contains("본문:\n처음", "(가운데 줄임)").endsWith("끝링크").doesNotContain("빠질곳");
        assertThat(question.length()).isLessThan(PostToCheck.START + PostToCheck.END + 100);
    }

    @Test
    void linksUnderWordsAreAdded() {
        assertThat(question("여기", "https://ad.example.com/")).endsWith("링크:\nhttps://ad.example.com/");
        assertThat(question("여기")).endsWith("본문:\n여기");
    }

    @Test
    void aCommentIsAskedAboutUnderItsPostsTitle() {
        var comment = new PostToCheck("자유", "하드 추천", "여기 싸요 010-1234-5678", List.of(), true);
        assertThat(comment.question()).contains("댓글이 달린 글의 제목: 하드 추천").endsWith("댓글:\n여기 싸요 (전화번호)");
        assertThat(comment.sameWords(new PostToCheck("자유", "고친 제목", "여기 싸요 010-1234-5678", List.of(), true)))
                .as("its post's title is not the comment's").isTrue();
    }
}
