package com.javaboard.service.wordfilter;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Every row is read once, newest first, a page at a time below the last id; the visitor can stop it. */
class WordScanPagesTest {

    private static final List<Long> IDS = LongStream.rangeClosed(1, 1_234).boxed().toList();

    private static List<Long> below(Long before, Integer size) {
        return IDS.reversed().stream().filter(id -> id < before).limit(size).toList();
    }

    private static WordScanItem item(Long id) {
        return new WordScanItem(String.valueOf(id), "", "", "", Instant.EPOCH);
    }

    @Test
    void readsEveryRowOnceNewestFirst() {
        var seen = new ArrayList<Long>();
        var pages = new ArrayList<Long>();
        var count = WordScanPages.scan((before, size) -> {
            pages.add(before);
            return below(before, size);
        }, id -> id, WordScanPagesTest::item, item -> seen.add(Long.valueOf(item.text())));

        assertThat(count).isEqualTo(1_234);
        assertThat(seen).isEqualTo(IDS.reversed());
        assertThat(pages).containsExactly(Long.MAX_VALUE, 735L, 235L);
    }

    @Test
    void stopsWhenTheVisitorSaysSo() {
        var seen = new ArrayList<Long>();
        var count = WordScanPages.scan(WordScanPagesTest::below, id -> id, WordScanPagesTest::item,
                item -> seen.add(Long.valueOf(item.text())) && seen.size() < 600);
        assertThat(count).isEqualTo(600);
        assertThat(seen.getLast()).isEqualTo(635L);
    }
}
