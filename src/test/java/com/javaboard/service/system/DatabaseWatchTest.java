package com.javaboard.service.system;

import com.javaboard.service.system.HealthCheck.Database;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Administrators are told of a database in trouble while it is, once per spell, and when it is over. */
class DatabaseWatchTest {

    private static final Instant START = Instant.parse("2026-12-22T00:00:00Z");

    private final HealthCheck health = mock(HealthCheck.class);
    private final DatabasePoolGauge gauge = mock(DatabasePoolGauge.class);
    private final AdminAlerts alerts = mock(AdminAlerts.class);
    private final List<UrgentNotice> notices = new ArrayList<>();
    private final DatabaseWatch watch = new DatabaseWatch(health, gauge, alerts,
            event -> notices.add((UrgentNotice) event), () -> Duration.ofMinutes(1));

    @BeforeEach
    void well() {
        when(alerts.raise(anyString(), anyString(), anyString(), anyString())).thenReturn(true);
        when(alerts.takeMissed()).thenAnswer(call -> new LinkedHashSet<String>());
        now(Database.OK, 2, 0);
    }

    @Test
    void aDatabaseThatDoesNotAnswerIsToldWithoutItAndWrittenDownWhenItIsBack() {
        when(alerts.raise(anyString(), anyString(), anyString(), anyString())).thenReturn(false);
        now(Database.NO_ANSWER, 0, 3);

        check(0, 20);
        assertThat(notices).isEmpty();
        check(40, 60, 80);
        assertThat(notices).extracting(UrgentNotice::title).containsExactly("DB 응답 없음");

        when(alerts.takeMissed()).thenReturn(new LinkedHashSet<>(List.of("DB 응답 없음", "예약 작업 실패: 가",
                "예약 작업 실패: 나", "예약 작업 실패: 다", "예약 작업 실패: 라", "예약 작업 실패: 마", "예약 작업 실패: 바", "서버 오류: 가짜")));
        now(Database.OK, 1, 0);
        check(300);
        assertThat(notices).extracting(UrgentNotice::title)
                .containsExactly("DB 응답 없음", "DB 다시 정상", "DB가 잠깐 끊겨 실패한 작업",
                        "DB가 잠깐 끊긴 동안 생긴 알림");
        assertThat(notices.get(1).message()).contains("'DB 응답 없음'", "약 5분 만에");
        assertThat(notices.get(2).message()).isEqualTo("가, 나, 다, 라, 마 외 1가지. DB는 다시 정상입니다.");
        assertThat(notices.get(3).message()).isEqualTo("서버 오류: 가짜. DB는 다시 정상입니다.");
        verify(alerts, times(2)).raise(eq(DatabaseWatch.KIND), eq("db-no-answer"), eq("DB 응답 없음"), anyString());
        verify(alerts).raise(eq(DatabaseWatch.KIND), eq("db-no-answer"), any(), contains("약 5분 만에"));
    }

    @Test
    void aShortRestartIsNotTold() {
        now(Database.NO_ANSWER, 0, 0);
        check(0, 20);
        now(Database.OK, 0, 0);
        check(40);
        now(Database.NO_ANSWER, 0, 0);
        check(60, 80);
        assertThat(notices).isEmpty();
        verify(alerts, never()).raise(any(), any(), any(), any());
    }

    @Test
    void aDatabaseThatRefusesWritesIsTold() {
        now(Database.READ_ONLY, 1, 0);
        check(0, 30);
        assertThat(notices).extracting(UrgentNotice::title).containsExactly("DB에 쓸 수 없음");
    }

    @Test
    void requestsWaitingForAConnectionAsLongAsTheSettingAreToldOncePerSpell() {
        check(0);
        now(Database.OK, 8, 3);
        check(20, 60);
        assertThat(notices).isEmpty();
        // The pool is so short that the check itself gets no connection: still the pool, not the database. The two
        // connections left are only for requests that have one already.
        now(Database.NO_ANSWER, 8, 40);
        check(80, 100);
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.title()).isEqualTo("DB 연결 부족");
            assertThat(notice.message()).contains("60초", "사용 8 / 10, 대기 40");
        });
        verify(alerts, times(1)).raise(eq(DatabaseWatch.KIND), eq("db-pool"), eq("DB 연결 부족"), any());
    }

    @Test
    void aDatabaseComingAndGoingIsToldEveryTenMinutesAtMost() {
        for (int second = 0; second < 1200; second += 20) {
            now(second % 100 == 80 ? Database.OK : Database.NO_ANSWER, 0, 0);
            check(second);
        }
        assertThat(notices).filteredOn(notice -> notice.title().equals("DB 응답 없음")).hasSize(2);
    }

    private void now(Database database, int active, int waiting) {
        when(health.database()).thenReturn(database);
        when(gauge.usage()).thenReturn(Optional.of(new DatabasePoolGauge.Usage(active, 10, 2, waiting)));
    }

    private void check(int... seconds) {
        for (int second : seconds) {
            watch.check(START.plusSeconds(second));
        }
    }
}
