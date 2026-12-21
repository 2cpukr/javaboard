package com.javaboard.service.storage;

import org.junit.jupiter.api.Test;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Random file names: 32 hex characters that never begin with "ad" (ad blockers hide such addresses). */
class LocalFilesNameTest {

    @Test
    void aRandomNameIsHexAndNeverBeginsWithAd() {
        assertThat(Stream.generate(LocalFiles::randomName).limit(20_000))
                .allSatisfy(name -> assertThat(name).matches("[0-9a-f]{32}").doesNotStartWith("ad"));
    }
}
