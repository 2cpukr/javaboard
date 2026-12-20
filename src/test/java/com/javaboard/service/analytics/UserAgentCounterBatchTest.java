package com.javaboard.service.analytics;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.analytics.UserAgentDailyStatRepository;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

/** User-Agent counts are written in batches, and only a failed batch is tried again. */
class UserAgentCounterBatchTest {

    @Test
    void writesInBatchesAndKeepsOnlyTheFailedBatch() {
        var updateOrInsert = mock(UpdateOrInsert.class);
        var batches = new ArrayList<List<?>>();
        var failNext = new boolean[]{true};
        doAnswer(call -> {
            List<?> batch = List.copyOf((Collection<?>) call.getArgument(0));
            if (failNext[0]) {
                failNext[0] = false;
                throw new IllegalStateException("another server inserted a row first");
            }
            batches.add(batch);
            return null;
        }).when(updateOrInsert).applyAll(any(), any(), any());
        var counter = new UserAgentCounter(mock(UserAgentDailyStatRepository.class), updateOrInsert,
                new StorageTimeZone("Asia/Seoul"), mock(NewTransaction.class), new SettingCache(mock(SiteSettingRepository.class)),
                Duration.ZERO, false, 2);
        for (int i = 0; i < 5; i++) {
            counter.count("Batch-Agent-" + i, false);
        }

        counter.flush();
        // Three batches (2, 2, 1): the first failed, the other two were written.
        assertThat(batches).extracting(List::size).containsExactlyInAnyOrder(2, 1);

        counter.flush();
        // Only the failed batch's two User-Agents are written again.
        assertThat(batches).hasSize(3);
        assertThat(batches.get(2)).hasSize(2);
        var written = batches.stream().flatMap(List::stream).map(Object::toString).toList();
        for (int i = 0; i < 5; i++) {
            var agent = "Batch-Agent-" + i;
            assertThat(written).filteredOn(row -> row.contains(agent + "]")).hasSize(1);
        }

        counter.flush();
        assertThat(batches).hasSize(3);
    }
}
