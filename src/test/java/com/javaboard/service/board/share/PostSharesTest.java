package com.javaboard.service.board.share;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A web editor post's first picture is its link preview's picture when it has no attached one (design review 21, R09). */
class PostSharesTest {

    @Test
    void theFirstEditorPictureIsFound() {
        var html = "<p>글</p><img src=\"/boards/free/images/12\" srcset=\"/boards/free/images/12?size=small 640w\" alt=\"\">"
                + "<img src=\"/boards/free/images/13\">";
        assertThat(PostShares.editorImage(html)).hasValue("/boards/free/images/12");
    }

    @Test
    void aTextPostOrOneWithoutPicturesHasNone() {
        assertThat(PostShares.editorImage(null)).isEmpty();
        assertThat(PostShares.editorImage("<p>사진 없음</p>")).isEmpty();
        assertThat(PostShares.editorImage("<img src=\"https://elsewhere.example/x.png\">")).as("only the site's own pictures")
                .isEmpty();
    }
}
