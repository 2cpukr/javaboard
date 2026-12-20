package com.javaboard.service.attendance;

import com.javaboard.service.point.policy.PointPolicySection;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** Attendance points on the point policy page, while attendance is on (the same rules as the attendance page shows). */
@Component
public class AttendancePointPolicy implements PointPolicySection {

    private final AttendanceSettings settings;
    private final AttendanceGames games;

    public AttendancePointPolicy(AttendanceSettings settings, AttendanceGames games) {
        this.settings = settings;
        this.games = games;
    }

    @Override
    public int order() {
        return 30;
    }

    @Override
    public Optional<Section> section(Authentication viewer) {
        if (!settings.enabled()) {
            return Optional.empty();
        }
        var lines = List.copyOf(games.current().ruleLines());
        return Optional.of(new Section("attendance", "출석체크", lines, List.of(), "/attendance", "출석체크 하기"));
    }
}
