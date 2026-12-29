package com.javaboard.dto.board;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CommentPhotoTest {

    @Test
    void aPhotoFitsBothWaysAndIsNeverEnlarged() {
        assertThat(CommentPhoto.fit(1920, 1080, 800, 480)).isEqualTo(new CommentPhoto(1920, 800, 480, 270));
        assertThat(CommentPhoto.fit(1080, 2340, 800, 480)).isEqualTo(new CommentPhoto(1080, 800, 222, 480));
        assertThat(CommentPhoto.fit(60, 40, 800, 480)).isEqualTo(new CommentPhoto(60, 60, 60, 40));
        assertThat(CommentPhoto.fit(1920, 1080, 800, 1000)).as("not past the board's copy").isEqualTo(new CommentPhoto(1920, 800, 800, 450));
        assertThat(CommentPhoto.fit(10_000, 1, 800, 480).shownHeight()).isEqualTo(1);
    }

    @Test
    void theLargerCopyIsTakenOnlyWhereTheSmallOneWouldBeBlurred() {
        assertThat(CommentPhoto.fit(1920, 1080, 800, 480).sources("/p")).isEqualTo("/p");
        assertThat(CommentPhoto.fit(1080, 2340, 800, 480).sources("/p")).isEqualTo("/p?size=small 400w, /p 800w");
        assertThat(CommentPhoto.fit(400, 300, 800, 480).hasLargerCopy()).isFalse();
    }
}
