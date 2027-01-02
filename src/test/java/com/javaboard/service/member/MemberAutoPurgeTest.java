package com.javaboard.service.member;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.member.PurgeDue;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The daily purge reads on past members it could not purge (design review 02, R04): with the oldest hundred failing,
 * the ones after them are still purged in the same run, members that withdrew at the same moment are each tried once,
 * and the failed ones are tried again on the next run.
 */
class MemberAutoPurgeTest {

    private static final Instant LONG_AGO = Instant.parse("2020-01-01T00:00:00Z");

    private final List<PurgeDue> withdrawn = new ArrayList<>();
    private final List<Long> tried = new ArrayList<>();
    private final Set<Long> purged = new java.util.HashSet<>();
    private Set<Long> failing = Set.of();

    private MemberAutoPurge autoPurge() {
        return autoPurge(null);
    }

    private MemberAutoPurge autoPurge(String days) {
        var users = mock(UserRepository.class);
        when(users.findPurgeDue(any(), any(), any(), any())).thenAnswer(call -> {
            Instant afterAt = call.getArgument(1);
            Long afterId = call.getArgument(2);
            Pageable page = call.getArgument(3);
            return withdrawn.stream()
                    .filter(member -> !purged.contains(member.id()))
                    .filter(member -> member.withdrawnAt().isAfter(afterAt)
                            || member.withdrawnAt().equals(afterAt) && member.id() > afterId)
                    .sorted(Comparator.comparing(PurgeDue::withdrawnAt).thenComparing(PurgeDue::id))
                    .limit(page.getPageSize()).toList();
        });
        var purges = mock(MemberPurgeService.class);
        when(purges.purgeWithdrawnBefore(any(), any())).thenAnswer(call -> {
            Long id = call.getArgument(0);
            tried.add(id);
            if (failing.contains(id)) {
                throw new IllegalStateException("cannot purge member@example.com");
            }
            return purged.add(id);
        });
        var settings = mock(SiteSettingRepository.class);
        when(settings.findById(any())).thenReturn(Optional.ofNullable(days)
                .map(value -> new SiteSetting(MemberAutoPurge.DAYS_KEY, value, "NUMBER", null)));
        return new MemberAutoPurge(users, purges, new SettingCache(settings, Duration.ZERO));
    }

    private void withdraw(long id, Instant at) {
        withdrawn.add(new PurgeDue(id, at));
    }

    @Test
    void administratorsReadHowLongAWithdrawnMembersNameStaysTaken() {
        assertThat(autoPurge().untilPurged()).startsWith("30일 뒤 저절로 완전 삭제됩니다.");
        assertThat(autoPurge("7").untilPurged()).startsWith("7일 뒤 저절로 완전 삭제됩니다.");
        assertThat(autoPurge("1년").untilPurged()).startsWith("1년 뒤 저절로 완전 삭제됩니다.");
        assertThat(autoPurge("0").untilPurged()).startsWith("저절로 완전 삭제되지 않습니다.").doesNotContain("일 뒤");
    }

    @Test
    void membersAfterAHundredFailuresArePurgedInTheSameRun() {
        for (long id = 1; id <= 250; id++) {
            withdraw(id, LONG_AGO.plusSeconds(id));
        }
        failing = new java.util.HashSet<>(java.util.stream.LongStream.rangeClosed(1, 100).boxed().toList());
        var autoPurge = autoPurge();

        assertThat(autoPurge.purgeDue()).isEqualTo(150);
        assertThat(purged).contains(101L, 250L).doesNotContain(1L, 100L);
        assertThat(tried).as("each member tried once a run").doesNotHaveDuplicates().hasSize(250);

        failing = Set.of();
        tried.clear();
        assertThat(autoPurge.purgeDue()).as("the failed ones on the next run").isEqualTo(100);
        assertThat(tried).hasSize(100);
    }

    @Test
    void membersWhoWithdrewAtTheSameMomentAreEachTriedOnce() {
        for (long id = 1; id <= 230; id++) {
            withdraw(id, LONG_AGO);
        }
        failing = Set.of(7L, 150L);
        var autoPurge = autoPurge();

        assertThat(autoPurge.purgeDue()).isEqualTo(228);
        assertThat(tried).doesNotHaveDuplicates().hasSize(230);
    }
}
