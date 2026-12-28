package com.javaboard.service.banner;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Which lines ads.txt takes: what advertising systems read, never a pasted ad code or an AdSense id with "ca-". */
class AdsTxtLinesTest {

    @Test
    void keepsTheLinesAdvertisingSystemsReadAndTidiesTheSpaces() {
        assertThat(AdsTxt.normalize("  google.com, pub-0000000000000000, DIRECT, f08c47fec0942fa0 \r\n\r\n"
                + "# 다른 광고\r\nads.example.co.kr,12-ab,reseller # 메모\nOWNERDOMAIN=example.com\n\n"))
                .hasValue("google.com, pub-0000000000000000, DIRECT, f08c47fec0942fa0\n\n"
                        + "# 다른 광고\nads.example.co.kr,12-ab,reseller # 메모\nOWNERDOMAIN=example.com");
        assertThat(AdsTxt.normalize("   \n ")).hasValue("");
        assertThat(AdsTxt.normalize(null)).hasValue("");
    }

    @ParameterizedTest
    @ValueSource(strings = {"pub-0000000000000000", "google.com, ca-pub-0000000000000000, DIRECT, f08c47fec0942fa0",
            "google.com, pub-0000000000000000", "google.com pub-0000000000000000 DIRECT",
            "google.com, pub-0000000000000000, OWNER", "<script src=\"https://example.com/a.js\"></script>",
            "google.com, pub-1, DIRECT\n안녕하세요"})
    void refusesWhatTheyCannotRead(String text) {
        assertThat(AdsTxt.normalize(text)).isEmpty();
    }

    @Test
    void refusesATextThatIsTooLong() {
        assertThat(AdsTxt.normalize("#" + "a".repeat(AdsTxt.MAX_LENGTH - 1))).isPresent();
        assertThat(AdsTxt.normalize("#" + "a".repeat(AdsTxt.MAX_LENGTH))).isEmpty();
    }
}
