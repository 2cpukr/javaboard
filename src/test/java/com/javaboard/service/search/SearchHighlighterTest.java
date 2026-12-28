package com.javaboard.service.search;

import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.search.Highlight;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SearchHighlighterTest {

    @Test
    void wordsAreSplitLowerCasedAndCapped() {
        assertThat(SearchWords.of("  Java  스프링 java a b c d ").words()).containsExactly("java", "스프링", "a", "b", "c");
        assertThat(SearchWords.of(" ").isEmpty()).isTrue();
        assertThat(SearchWords.likePattern("50%_off\\")).isEqualTo("%50\\%\\_off\\\\%");
    }

    @Test
    void aSignAloneIsNoWordOfAPostSearchUnlessThereIsNothingElse() {
        assertThat(SearchWords.ofPosts("R740 / R750 -").words()).containsExactly("r740", "r750");
        assertThat(SearchWords.ofPosts("C++ .NET 8").words()).containsExactly("c++", ".net", "8");
        assertThat(SearchWords.ofPosts("/ ---").words()).containsExactly("/", "---");
        assertThat(SearchWords.ofPosts(null).isEmpty()).isTrue();
    }

    @Test
    void wordsAreToldApartByTheirLettersNotTheirBytes() {
        var words = SearchWords.of("E5 2699 팬 소음기 😀😀");
        assertThat(words.from(3).words()).containsExactly("2699", "소음기");
        assertThat(words.under(3).words()).containsExactly("e5", "팬", "😀😀");
    }

    @Test
    void matchesAreMarkedIgnoringCaseLongerWordsFirst() {
        assertThat(SearchHighlighter.parts("Spring 스프링부트", SearchWords.of("spring 스프링 스프링부트"))).containsExactly(
                new Highlight("Spring", true), new Highlight(" ", false), new Highlight("스프링부트", true));
        assertThat(SearchHighlighter.parts("없음", SearchWords.of("단어"))).containsExactly(new Highlight("없음", false));
    }

    @Test
    void theSnippetIsAboutTheLongestWordAShortOneIsInManyADate() {
        var text = "2026-08-08에 올린 글. " + "가".repeat(200) + " ESXi 8.0 설치기";
        var snippet = SearchHighlighter.snippet(text, SearchWords.of("8 esxi"));
        assertThat(snippet).contains(new Highlight("ESXi", true));
        assertThat(snippet.getFirst().text()).startsWith("…가");
        assertThat(SearchHighlighter.snippet("8월에 올린 글", SearchWords.of("esxi 8")).getFirst()).isEqualTo(new Highlight("8", true));
        assertThat(SearchHighlighter.contains("Dell 팬 소음", SearchWords.of("r720 팬"))).isTrue();
        assertThat(SearchHighlighter.contains("Dell 팬 소음", SearchWords.of("r720 v4"))).isFalse();
    }

    @Test
    void theSnippetStartsNearTheFirstMatchOnOneLine() {
        var text = "가".repeat(100) + "\n찾는말 " + "나".repeat(300);
        var snippet = SearchHighlighter.snippet(text, SearchWords.of("찾는말"));
        assertThat(snippet.getFirst().text()).startsWith("…가");
        assertThat(snippet).contains(new Highlight("찾는말", true));
        assertThat(snippet.getLast().text()).endsWith("…");
        assertThat(String.join("", snippet.stream().map(Highlight::text).toList())).doesNotContain("\n")
                .hasSize(SearchHighlighter.SNIPPET_LENGTH + 2);
        assertThat(SearchHighlighter.snippet("짧은 글", SearchWords.of("없음"))).containsExactly(new Highlight("짧은 글", false));
    }

    @Test
    void theBeginningIsTheSnippetOfATextWithoutTheWords() {
        int length = SearchHighlighter.SNIPPET_LENGTH;
        for (var text : List.of("", " \n ", "짧은 글", "\t앞뒤 빈칸 \n", "한 줄\r\n\r\n  다음 줄\u000B\f끝", "가".repeat(length),
                "가".repeat(length) + "\n\n", "가".repeat(length) + "\n나", "가".repeat(length - 1) + "  나", "가".repeat(length - 1) + "  나다",
                "낱말 여럿 \n".repeat(2000), "빈칸\u00A0아님 \u3000 전각")) {
            assertThat(SearchHighlighter.beginning(text)).as("'%s'", text)
                    .isEqualTo(SearchHighlighter.snippet(text, SearchWords.of("없음")));
        }
    }
}
