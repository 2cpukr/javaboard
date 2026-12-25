package com.javaboard.dto.attendance;

/** The attendance settings form of the admin screen; {@code arrivalBonuses} is "100,50,30" (1st place first). */
public record AttendanceSettingsRequest(boolean enabled, int minPoints, int maxPoints, int minLength,
                                        int maxLength, int multiplier, String arrivalBonuses, int streakDays, int streakBonus,
                                        int pageSize) {
}
