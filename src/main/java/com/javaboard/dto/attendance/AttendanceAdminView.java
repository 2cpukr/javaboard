package com.javaboard.dto.attendance;

/** The attendance admin screen: the settings and which day it shows, with the days before and after it. */
public record AttendanceAdminView(AttendanceSettingsRequest settings, String date, String previous, String next) {

    /** One attendance of the day (a deleted one too), its member masked; {@code hides}: whether there is more to show. */
    public record Row(Long id, int arrivalRank, String nickname, String username, boolean hides, String greeting, int typedLength,
                      int drawnLength, int points, int streakDays, String time, boolean deleted) {
    }
}
