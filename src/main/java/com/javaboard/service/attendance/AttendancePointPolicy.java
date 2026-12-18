package com.javaboard.service.attendance;

import com.javaboard.dto.attendance.AttendancePage;
import com.javaboard.service.point.policy.PointPolicySection;
import com.javaboard.service.point.policy.PointText;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Attendance points on the point policy page, while attendance is on (the same rules as the attendance page shows). */
@Component
public class AttendancePointPolicy implements PointPolicySection {

    private final AttendanceSettings settings;
    private final AttendanceRpsRules rps;

    public AttendancePointPolicy(AttendanceSettings settings, AttendanceRpsRules rps) {
        this.settings = settings;
        this.rps = rps;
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
        if (rps.on()) {
            var lines = new ArrayList<>(rps.ruleLines());
            lines.add("한마디를 지우면 받은 포인트를 돌려놓습니다.");
            return Optional.of(new Section("attendance", "출석체크", List.copyOf(lines), List.of(), "/attendance", "출석체크 하기"));
        }
        var rules = new AttendancePage.Rules(settings.greetingLength(), settings.minPoints(), settings.maxPoints(),
                settings.multiplier(), settings.arrivalBonuses(), settings.streakDays(), settings.streakBonus(), true);
        var lines = new ArrayList<String>();
        lines.add("하루 한 번 덕담을 쓰고 출석하면 " + rules.randomText() + " 중 무작위로 받습니다.");
        if (rules.multiplier() > 1) {
            lines.add("덕담 글자 수가 그날 뽑힌 수와 같으면 기본 점수가 " + rules.multiplier() + "배가 됩니다.");
        }
        if (!rules.arrivalText().isEmpty()) {
            lines.add("먼저 출석한 순서대로 더 받습니다: " + rules.arrivalText() + ".");
        }
        if (rules.streakDays() > 0 && rules.streakBonus() > 0) {
            lines.add(rules.streakDays() + "일 연속으로 출석할 때마다 " + PointText.plain(rules.streakBonus()) + "을 더 받습니다.");
        }
        lines.add("덕담을 지우면 받은 포인트를 돌려놓습니다.");
        return Optional.of(new Section("attendance", "출석체크", List.copyOf(lines), List.of(), "/attendance", "출석체크 하기"));
    }
}
