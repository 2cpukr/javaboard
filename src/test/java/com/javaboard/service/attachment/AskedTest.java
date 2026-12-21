package com.javaboard.service.attachment;

import com.javaboard.service.attachment.AttachmentFileService.Asked;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class AskedTest {

    @ParameterizedTest
    @CsvSource(nullValues = "-none-", value = {
            "GET, -none-, WHOLE",
            "GET, bytes=0-, WHOLE",
            "GET, bytes=0-499, WHOLE",
            "GET, 'bytes=0-99, 200-299', WHOLE",
            "GET, bytes=000-, WHOLE",
            "GET, items=5-, WHOLE",
            "GET, bytes=abc-, WHOLE",
            "GET, bytes=500-, REST",
            "GET, ' bytes=500-999', REST",
            "GET, bytes=-500, REST",
            "HEAD, -none-, HEADERS",
            "HEAD, bytes=0-, HEADERS",
    })
    void onlyARequestStartingTheFileIsADownload(String method, String range, Asked expected) {
        assertThat(Asked.of(method, range)).isEqualTo(expected);
    }
}
