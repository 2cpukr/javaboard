package com.javaboard.service.attendance;

import com.javaboard.service.board.home.QuickIconSource;
import com.javaboard.service.board.home.QuickIcons.QuickIcon;
import org.springframework.stereotype.Component;

import java.util.List;

/** 출석체크 among the icon shortcuts. */
@Component
class AttendanceQuickIcon implements QuickIconSource {

    private final AttendanceSettings settings;

    AttendanceQuickIcon(AttendanceSettings settings) {
        this.settings = settings;
    }

    @Override
    public List<QuickIcon> quickIcons() {
        return settings.enabled() ? List.of(new QuickIcon("attendance", "출석체크", "/attendance",
                "fragments/quick-icons :: calendar", 0, false, false, true)) : List.of();
    }
}
