package com.javaboard.dto.board;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Comments' video addresses: the sites' usual forms are read, only the video's number is kept, anything else is refused. */
class VideoLinkTest {

    private static String url(String address) {
        return VideoLink.parse(address).map(VideoLink::url).orElse(null);
    }

    @Test
    void youtubeVideosAndShorts() {
        assertThat(url("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10s")).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertThat(url("https://m.youtube.com/watch?feature=share&v=dQw4w9WgXcQ")).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertThat(url("https://youtu.be/dQw4w9WgXcQ?si=x")).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        var shorts = VideoLink.parse("https://youtube.com/shorts/abcdefghijk?feature=share").orElseThrow();
        assertThat(shorts.vertical()).isTrue();
        assertThat(shorts.url()).isEqualTo("https://www.youtube.com/shorts/abcdefghijk");
        assertThat(shorts.embedUrl()).isEqualTo("https://www.youtube-nocookie.com/embed/abcdefghijk");
    }

    @Test
    void tiktokAndInstagramReels() {
        var tiktok = VideoLink.parse("https://www.tiktok.com/@a.b_c/video/7234567890123456789?is_from_webapp=1").orElseThrow();
        assertThat(tiktok.url()).isEqualTo("https://www.tiktok.com/@a.b_c/video/7234567890123456789");
        assertThat(tiktok.embedUrl()).isEqualTo("https://www.tiktok.com/player/v1/7234567890123456789");
        assertThat(url("https://www.instagram.com/reel/C9xAbCdEf12/?igsh=x")).isEqualTo("https://www.instagram.com/reel/C9xAbCdEf12/");
        assertThat(url("https://instagram.com/reels/C9xAbCdEf12")).isEqualTo("https://www.instagram.com/reel/C9xAbCdEf12/");
        assertThat(VideoLink.parse("https://www.instagram.com/reel/C9xAbCdEf12/").orElseThrow().linkText()).isEqualTo("인스타그램에서 보기");
    }

    @Test
    void anythingElseIsRefused() {
        assertThat(VideoLink.parse(null)).isEmpty();
        assertThat(VideoLink.parse("javascript:alert(1)")).isEmpty();
        assertThat(VideoLink.parse("https://evil.example/watch?v=dQw4w9WgXcQ")).isEmpty();
        assertThat(VideoLink.parse("https://www.youtube.com.evil.example/watch?v=dQw4w9WgXcQ")).isEmpty();
        assertThat(VideoLink.parse("https://user@www.youtube.com/watch?v=dQw4w9WgXcQ")).isEmpty();
        assertThat(VideoLink.parse("https://www.youtube.com:8443/watch?v=dQw4w9WgXcQ")).isEmpty();
        assertThat(VideoLink.parse("https://www.youtube.com/watch?v=short")).isEmpty();
        assertThat(VideoLink.parse("https://vm.tiktok.com/ZMabc/")).isEmpty();
        assertThat(VideoLink.parse("https://www.instagram.com/someone/")).isEmpty();
        assertThat(VideoLink.parse("ftp://youtu.be/dQw4w9WgXcQ")).isEmpty();
    }
}
