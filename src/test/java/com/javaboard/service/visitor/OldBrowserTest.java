package com.javaboard.service.visitor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class OldBrowserTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Mozilla/4.0 (compatible; MSIE 5.5; Windows 95)                        | Windows 95
            Mozilla/5.0 (Windows 98; Win 9x 4.90) Gecko/20020604 Netscape6/6.2.2  | Windows 98
            Mozilla/4.0 (compatible; MSIE 6.0; Windows NT 5.1; SV1)               | Windows NT 5
            Mozilla/5.0 (compatible; MSIE 10.0; Windows NT 6.2; Trident/6.0)      | MSIE""")
    void namesWhatToBlock(String userAgent, String sign) {
        assertThat(OldBrowser.sign(userAgent)).contains(sign);
    }

    @Test
    void browsersOfTodayAreNotOld() {
        assertThat(OldBrowser.sign("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36")).isEmpty();
        assertThat(OldBrowser.sign("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15")).isEmpty();
        assertThat(OldBrowser.sign("")).isEmpty();
    }
}
