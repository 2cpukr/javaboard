package com.javaboard.dto.app;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AppDestinationTest {

    @Test
    void aPartOfAPostOpensThePostInTheApp() {
        for (var link : new String[]{"/boards/free/12", "/boards/free/12#giveaway", "/boards/free/12#poll"}) {
            var to = AppDestination.of(link);
            assertThat(to.kind()).as(link).isEqualTo("ARTICLE");
            assertThat(to.boardCode()).isEqualTo("free");
            assertThat(to.articleId()).isEqualTo(12);
            assertThat(to.commentId()).isNull();
        }
        assertThat(AppDestination.of("/boards/free/12?c=34").commentId()).isEqualTo(34);
        assertThat(AppDestination.of("/boards/free").kind()).isEqualTo("WEB");
    }
}
