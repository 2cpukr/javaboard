package com.javaboard.service.common;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IdCountsTest {

    @Test
    void groupedRowsBecomeCountsById() {
        var counts = IdCounts.of(List.of(new Object[]{1L, 3L}, new Object[]{2L, 7}));
        assertThat(counts).containsEntry(1L, 3L).containsEntry(2L, 7L).hasSize(2);
        assertThat(counts.getOrDefault(9L, 0L)).isZero();
        counts.put(9L, 1L);
        assertThat(IdCounts.of(List.of())).isEmpty();
    }
}
